<script setup lang="ts">
import {computed, onMounted, onUnmounted, ref, reactive} from "vue";
import {Message, Modal} from "@arco-design/web-vue";
import Request from "../../../api/Request";
import ItemPicker from "../../../components/ItemPicker.vue";
import InventoryManager from './InventoryManager.vue';
import {SanctionApi, type AccountSanctionSummary} from "../../../api/sanction";
import SanctionModal from "../../../components/SanctionModal.vue";

const loading = ref(false);
const inventoryVisible = ref(false);
const inventoryCharacter = ref<any>(null);
const openInventory = (character: any) => { inventoryCharacter.value = character; inventoryVisible.value = true; };

const sanctionMap = ref<Record<number, AccountSanctionSummary>>({});
const sanctionTarget = ref<{ visible: boolean; mId?: number; accountname?: string; characNo?: number; characName?: string }>({
	visible: false,
});

const openSanctionModal = (record: any) => {
	sanctionTarget.value = {
		visible: true,
		mId: Number(record?.mid || 0),
		accountname: record?.accountname,
		characNo: Number(record?.characNo || 0),
		characName: record?.characName,
	};
};

const loadSanctionSummaries = async (list: any[]) => {
	const mIds = Array.from(new Set((list || []).map((item) => Number(item.mid)).filter((id) => id > 0)));
	if (!mIds.length) {
		sanctionMap.value = {};
		return;
	}
	try {
		const res = await SanctionApi.accountSummary(mIds);
		sanctionMap.value = res.data || {};
	} catch {
		sanctionMap.value = {};
	}
};

const searchForm = reactive({
	pageNum: 1,
	pageSize: 10,
	account: "",
	name: "",
	job: "",
	minLev: undefined as number | undefined,
	maxLev: undefined as number | undefined
});

const pageResult = ref({
	page: 1,
	totalPageSize: 10,
	totalSize: 0,
	list: [] as any[]
});

const editOption = ref({
	open: false,
	form: {} as Record<string, any>
});

const defaultPvpGradeName = (grade: number) => {
	if (grade >= 0 && grade <= 9) return `${10 - grade}级`;
	if (grade >= 10 && grade <= 19) return `${grade - 9}段`;
	if (grade >= 20 && grade <= 29) return `至尊${grade - 19}`;
	if (grade === 30) return "斗神";
	return `等级 ${grade}`;
};

const defaultPvpGrades = Array.from({length: 31}, (_, grade) => ({
	grade,
	name: defaultPvpGradeName(grade),
	pvpPoint: undefined as number | undefined
}));

const progression = ref<{
	maxLevel: number;
	levels: Array<{ lev: number; exp: number }>;
	maxPvpGrade: number;
	pvpGrades: Array<{ grade: number; name: string; pvpPoint?: number }>;
}>({
	maxLevel: 100,
	levels: [],
	maxPvpGrade: 30,
	pvpGrades: defaultPvpGrades
});

const levelOption = ref({
	open: false,
	loading: false,
	characNo: 0,
	characName: "",
	currentLev: 1,
	lev: 1
});

const pvpOption = ref({
	open: false,
	loading: false,
	characNo: 0,
	characName: "",
	currentGrade: 0,
	pvpGrade: 0
});

interface BuffCatalogItem {
	itemId: number;
	name: string;
	category: string;
	effect: string;
	defaultDurationSeconds: number;
}

const buffCatalog = ref<BuffCatalogItem[]>([]);
const buffOption = ref({
	open: false,
	loading: false,
	loadingList: false,
	characNo: 0,
	characName: "",
	keyword: "",
	category: "全部",
	globalDurationSeconds: 1800,
	selectedIds: [] as number[],
	durations: {} as Record<number, number>
});

interface LuckTier {
	min: number;
	max: number;
	multiplier: number;
}

const buffTab = ref<"pvf" | "custom">("pvf");
const customBuff = ref({
	loading: false,
	loaded: false,
	unsupported: "",
	expEnabled: false,
	expMultiplier: 3,
	expDuration: 3600,
	expMin: 1.1,
	expMax: 50,
	expPresets: [1.5, 2, 3, 5, 10, 20, 50] as number[],
	expDesc: "",
	carrierItemId: 0,
	luckEnabled: false,
	luckPoint: 25000,
	luckDuration: 3600,
	luckMin: 1000,
	luckMax: 99999,
	luckTiers: [] as LuckTier[],
	luckDesc: ""
});

const luckPresetTiers = computed(() => customBuff.value.luckTiers.filter(tier => tier.multiplier > 1));
const luckMultiplierText = computed(() => {
	const point = Number(customBuff.value.luckPoint || 0);
	const tier = customBuff.value.luckTiers.find(t => point >= t.min && point <= t.max);
	return tier ? `×${tier.multiplier}` : "×1";
});

const autoCleanOption = ref({
	open: false,
	starting: false,
	stopping: false,
	characNo: 0,
	characName: "",
	jobId: "",
	status: "IDLE", // IDLE | RUNNING | COMPLETED | CANCELLED | FAILED
	phase: "",
	round: 0,
	totalCleared: 0,
	remainingEstimate: 0,
	deliveredItemKinds: 0,
	deliveredGold: 0,
	errorMessage: "",
	currentQuests: [] as Array<{ id: number; name: string; grade: string; type: string }>,
	logs: [] as string[]
});
let autoCleanTimer: number | null = null;

const sendMailOption = ref({
	open: false,
	receiveCharacNo: 0,
	receiveCharacName: ""
});

const mailForm = ref({
	sendCharacNo: 0,
	message: "",
	sendCharacName: "DNF Manageer",
	receiveCharacNo: 0,
	item: null as any,
	itemId: undefined as number | undefined,
	addInfo: 1,
	upgrade: 0,
	seperateUpgrade: 0,
	sealFlag: false,
	amplifyOption: undefined as number | undefined,
	amplifyValue: 0,
	gold: 0
});

const windowHeight = ref(window.innerHeight - 250);

const jobs = ref([
	{
		name: "鬼剑士(男)",
		subs: {
			"0": "未转职",
			"1": "剑魂", "2": "鬼泣", "3": "狂战士", "4": "阿修罗",
			"17": "剑圣", "18": "弑魂", "19": "狱血魔神", "20": "大暗黑天"
		}
	},
	{
		name: "格斗家(女)",
		subs: {
			"0": "未转职",
			"1": "气功师", "2": "散打", "3": "街霸", "4": "柔道家",
			"17": "百花缭乱", "18": "武神", "19": "毒王", "20": "暴风眼"
		}
	},
	{
		name: "神枪手(男)",
		subs: {
			"0": "未转职",
			"1": "漫游枪手", "2": "枪炮师", "3": "机械师", "4": "弹药专家",
			"17": "枪神", "18": "狂暴者", "19": "机械战神", "20": "大将军"
		}
	},
	{
		name: "魔法师(女)",
		subs: {
			"0": "未转职",
			"1": "元素师", "2": "召唤师", "3": "战斗法师", "4": "魔道学者",
			"17": "大魔导师", "18": "月之女皇", "19": "贝亚娜斗神", "20": "魔术师"
		}
	},
	{
		name: "圣职者(男)",
		subs: {
			"0": "未转职",
			"1": "圣骑士", "2": "蓝拳圣使", "3": "驱魔师", "4": "复仇者",
			"17": "天启者", "18": "神之手", "19": "龙斗士", "20": "末日守护者"
		}
	},
	{
		name: "神枪手(女)",
		subs: {
			"0": "未转职",
			"1": "漫游枪手", "2": "枪炮师", "3": "机械师", "4": "弹药专家",
			"17": "沾血蔷薇", "18": "重炮掌控者", "19": "机械之心", "20": "战争女神"
		}
	},
	{
		name: "暗夜使者(女)",
		subs: {
			"0": "未转职",
			"1": "刺客", "2": "死灵术士",
			"17": "银月", "18": "灵魂收割者"
		}
	},
	{
		name: "格斗家(男)",
		subs: {
			"0": "未转职",
			"1": "气功师", "2": "散打", "3": "街霸", "4": "柔道家",
			"17": "狂虎帝", "18": "武极", "19": "千手罗汉", "20": "风林火山"
		}
	},
	{
		name: "魔法师(男)",
		subs: {
			"0": "未转职",
			"1": "元素师", "2": "冰结者",
			"17": "元素爆破师", "18": "冰冻之心"
		}
	},
	{
		name: "黑暗武士(男)",
		subs: {
			"0": "未转职",
			"1": "黑暗武士",
			"17": "自我觉醒"
		}
	}
]);

const getJobName = (job: number | string | undefined) => {
	const index = Number(job);
	return jobs.value[index]?.name ?? `未知职业(${job ?? "-"})`;
};

const getGrowTypeName = (job: number | string | undefined, growType: number | string | undefined) => {
	const jobIndex = Number(job);
	const key = String(growType ?? "");
	const subs = jobs.value[jobIndex]?.subs as Record<string, string> | undefined;
	return subs?.[key] ?? `_:${growType ?? "-"}`;
};

const formatPvpGrade = (grade: number | undefined | null) => {
	const g = Number(grade ?? 0);
	const matched = progression.value.pvpGrades.find((item) => item.grade === g);
	return matched ? `${matched.name} (${g})` : `${defaultPvpGradeName(g)} (${g})`;
};

const previewExp = computed(() => {
	const found = progression.value.levels.find((item) => item.lev === levelOption.value.lev);
	return found ? found.exp : undefined;
});

const previewPvpPoint = computed(() => {
	const found = progression.value.pvpGrades.find((item) => item.grade === pvpOption.value.pvpGrade);
	return found?.pvpPoint;
});

const loadProgression = async () => {
	try {
		const res = await Request.get<any>("api/v1/charac/progression");
		if (res.data) {
			progression.value = res.data;
		}
	} catch {
		// Fall back to default rank labels; server still computes authoritative values on save.
	}
};

const search = (resetPage = false) => {
	if (resetPage) {
		searchForm.pageNum = 1;
	}

	let url = `api/v1/charac?page=${searchForm.pageNum}&pageSize=${searchForm.pageSize}`;
	url += searchForm.name ? `&name=${searchForm.name}` : "";
	url += searchForm.account ? `&account=${searchForm.account}` : "";
	url += searchForm.job !== "" && searchForm.job !== undefined ? `&job=${searchForm.job}` : "";
	url += searchForm.minLev ? `&minLev=${searchForm.minLev}` : "";
	url += searchForm.maxLev ? `&maxLevel=${searchForm.maxLev}` : "";

	loading.value = true;
	Request.get(url).then((response) => {
		pageResult.value = response.data;
		if (pageResult.value && typeof (pageResult.value as any).page === "number") {
			searchForm.pageNum = (pageResult.value as any).page;
		}
		loadSanctionSummaries(pageResult.value?.list || []);
	}).catch((e: any) => {
		Message.error(e?.message || "查询失败");
	}).finally(() => {
		loading.value = false;
	});
};

const onPageChange = (page: number) => {
	searchForm.pageNum = page;
	search(false);
};

const onPageSizeChange = (pageSize: number) => {
	searchForm.pageSize = pageSize;
	search(true);
};

const openEdit = (record: any) => {
	const form = JSON.parse(JSON.stringify(record || {}));
	form.growType = getGrowTypeName(form.job, form.growType);
	form.job = getJobName(form.job);
	editOption.value.form = form;
	editOption.value.open = true;
};

const submitEdit = async () => {
	if (!editOption.value.form?.characNo) return;
	const payload = {...editOption.value.form};
	delete payload.job;
	delete payload.growType;
	try {
		await Request.put("api/v1/charac", payload);
		Message.success("修改成功，请上游戏查看");
		editOption.value.open = false;
		search(false);
	} catch (e: any) {
		Message.error(e?.message || "修改失败");
	}
};

const openSendMail = (record: any) => {
	sendMailOption.value.receiveCharacNo = record?.characNo ?? 0;
	sendMailOption.value.receiveCharacName = record?.characName ?? "";
	mailForm.value = {
		sendCharacNo: 0,
		message: "",
		sendCharacName: "DNF Manageer",
		receiveCharacNo: record?.characNo ?? 0,
		item: null,
		itemId: undefined,
		addInfo: 1,
		upgrade: 0,
		seperateUpgrade: 0,
		sealFlag: false,
		amplifyOption: undefined,
		amplifyValue: 0,
		gold: 0
	};
	sendMailOption.value.open = true;
};

const submitSendMail = async () => {
	mailForm.value.receiveCharacNo = sendMailOption.value.receiveCharacNo;
	mailForm.value.itemId = mailForm.value.itemId ?? mailForm.value.item?.id;
	if (!mailForm.value.itemId) {
		Message.error("请选择物品或输入物品 ID");
		return;
	}
	const payload = {
		sendCharacNo: mailForm.value.sendCharacNo,
		message: mailForm.value.message,
		sendCharacName: mailForm.value.sendCharacName,
		receiveCharacNo: mailForm.value.receiveCharacNo,
		itemId: mailForm.value.itemId,
		addInfo: mailForm.value.addInfo,
		upgrade: mailForm.value.upgrade,
		seperateUpgrade: mailForm.value.seperateUpgrade,
		sealFlag: mailForm.value.sealFlag,
		amplifyOption: mailForm.value.amplifyOption ?? 0,
		amplifyValue: mailForm.value.amplifyValue,
		gold: mailForm.value.gold
	};
	try {
		const response = await Request.post<{ notification: string }>("api/v1/postal", payload);
		if (response.data?.notification === 'sent') {
			Message.success("邮件已发送，并已通知游戏服务");
		} else {
			Message.warning("邮件已保存，在线提醒暂未确认；请稍后查看邮箱，必要时重新选择角色");
		}
		sendMailOption.value.open = false;
	} catch (e: any) {
		Message.error(e?.message || "发送失败");
	}
};

const overTasks = (characNo: number) => {
	Modal.confirm({
		title: "提示",
		content: "将已接任务推进到可交付状态；角色在线时直接下发收集类物品/金币并实时更新，离线时通过邮件补发。确定继续吗？",
		okText: "确定",
		cancelText: "取消",
		onOk: async () => {
			try {
				await Request.post(`api/v1/charac/${characNo}/overTasks`, null, { timeout: 20000 });
				Message.success("操作成功!");
			} catch (e: any) {
				Message.error(e?.message || "操作失败");
			}
		}
	});
};

const filteredBuffCatalog = computed(() => {
	const kw = buffOption.value.keyword.trim().toLowerCase();
	const cat = buffOption.value.category;
	return buffCatalog.value.filter(item => {
		if (cat !== "全部" && item.category !== cat) return false;
		if (!kw) return true;
		return item.name.toLowerCase().includes(kw)
			|| item.effect.toLowerCase().includes(kw)
			|| String(item.itemId).includes(kw);
	});
});

const loadBuffCatalog = async () => {
	if (buffCatalog.value.length > 0) return;
	buffOption.value.loadingList = true;
	try {
		const res = await Request.get<BuffCatalogItem[]>("api/v1/charac/buffs");
		buffCatalog.value = res.data || [];
	} catch (e: any) {
		Message.error(e?.message || "加载 Buff 列表失败");
	} finally {
		buffOption.value.loadingList = false;
	}
};

const openBuffModal = async (record: any) => {
	buffOption.value.open = true;
	buffTab.value = "pvf";
	loadCustomBuffTypes();
	buffOption.value.characNo = record?.characNo ?? 0;
	buffOption.value.characName = record?.characName ?? "";
	buffOption.value.selectedIds = [];
	buffOption.value.keyword = "";
	buffOption.value.category = "全部";
	await loadBuffCatalog();
	const nextDurations: Record<number, number> = {};
	for (const item of buffCatalog.value) {
		nextDurations[item.itemId] = buffOption.value.durations[item.itemId] || buffOption.value.globalDurationSeconds || item.defaultDurationSeconds || 1800;
	}
	buffOption.value.durations = nextDurations;
};

const toggleBuffSelection = (itemId: number, checked: boolean) => {
	const ids = buffOption.value.selectedIds;
	if (checked) {
		if (!ids.includes(itemId)) {
			if (ids.length >= 50) {
				Message.warning("单次最多选择 50 个 Buff");
				return;
			}
			buffOption.value.selectedIds = [...ids, itemId];
			if (!buffOption.value.durations[itemId]) {
				buffOption.value.durations[itemId] = buffOption.value.globalDurationSeconds || 1800;
			}
		}
	} else {
		buffOption.value.selectedIds = ids.filter(id => id !== itemId);
	}
};

const applyGlobalBuffDuration = (seconds: number) => {
	buffOption.value.globalDurationSeconds = seconds;
	for (const id of buffOption.value.selectedIds) {
		buffOption.value.durations[id] = seconds;
	}
};

const loadCustomBuffTypes = async () => {
	if (customBuff.value.loaded) return;
	customBuff.value.loading = true;
	try {
		const res = await Request.get<any>("api/v1/charac/buffs/custom");
		const data = res.data || {};
		customBuff.value.unsupported = data.unsupported || "";
		for (const type of data.types || []) {
			if (type.type === "EXP") {
				customBuff.value.expMin = type.min;
				customBuff.value.expMax = type.max;
				customBuff.value.expPresets = type.presets || customBuff.value.expPresets;
				customBuff.value.expMultiplier = type.defaultValue ?? 3;
				customBuff.value.expDuration = type.defaultDurationSeconds ?? 3600;
				customBuff.value.expDesc = type.description || "";
				customBuff.value.carrierItemId = type.carrierItemId || 0;
			} else if (type.type === "LUCK") {
				customBuff.value.luckMin = type.min;
				customBuff.value.luckMax = type.max;
				customBuff.value.luckTiers = type.tiers || [];
				customBuff.value.luckPoint = type.defaultValue ?? 25000;
				customBuff.value.luckDuration = type.defaultDurationSeconds ?? 3600;
				customBuff.value.luckDesc = type.description || "";
			}
		}
		customBuff.value.loaded = true;
	} catch (e: any) {
		Message.error(e?.message || "加载自定义 Buff 类型失败");
	} finally {
		customBuff.value.loading = false;
	}
};

const submitCustomBuffs = async () => {
	if (!buffOption.value.characNo) return;
	const buffs: any[] = [];
	if (customBuff.value.expEnabled) {
		buffs.push({
			type: "EXP",
			multiplier: Number(customBuff.value.expMultiplier),
			durationSeconds: Math.max(1, Number(customBuff.value.expDuration || 0))
		});
	}
	if (customBuff.value.luckEnabled) {
		buffs.push({
			type: "LUCK",
			luckPoint: Number(customBuff.value.luckPoint),
			durationSeconds: Math.max(0, Number(customBuff.value.luckDuration || 0))
		});
	}
	if (buffs.length === 0) {
		Message.warning("请至少启用一项自定义 Buff");
		return;
	}
	buffOption.value.loading = true;
	try {
		const res = await Request.post<any>(`api/v1/charac/${buffOption.value.characNo}/buffs/custom`, { buffs }, { timeout: 30000 });
		Message.success(`已为在线角色应用 ${res.data?.appliedCount ?? buffs.length} 个自定义 Buff`);
		buffOption.value.open = false;
	} catch (e: any) {
		Message.error(e?.message || "应用自定义 Buff 失败");
	} finally {
		buffOption.value.loading = false;
	}
};

const onBuffOk = () => (buffTab.value === "custom" ? submitCustomBuffs() : submitBuffs());

const submitBuffs = async () => {
	if (!buffOption.value.characNo) return;
	if (buffOption.value.selectedIds.length === 0) {
		Message.warning("请至少选择一个 Buff");
		return;
	}
	buffOption.value.loading = true;
	try {
		const buffs = buffOption.value.selectedIds.map(itemId => ({
			itemId,
			durationSeconds: Math.max(1, Number(buffOption.value.durations[itemId] || buffOption.value.globalDurationSeconds || 1800))
		}));
		const res = await Request.post<{ appliedCount: number }>(
			`api/v1/charac/${buffOption.value.characNo}/buffs`,
			{ buffs },
			{ timeout: 20000 }
		);
		Message.success(`已为在线角色附加 ${res.data?.appliedCount ?? buffs.length} 个 Buff 并同步至游戏端`);
		buffOption.value.open = false;
	} catch (e: any) {
		Message.error(e?.message || "附加 Buff 失败");
	} finally {
		buffOption.value.loading = false;
	}
};

const stopAutoCleanPolling = () => {
	if (autoCleanTimer !== null) {
		window.clearInterval(autoCleanTimer);
		autoCleanTimer = null;
	}
};

const applyAutoCleanStatus = (data: any) => {
	if (!data) return;
	autoCleanOption.value.jobId = data.jobId || autoCleanOption.value.jobId;
	autoCleanOption.value.status = data.status || "IDLE";
	autoCleanOption.value.phase = data.phase || "";
	autoCleanOption.value.round = Number(data.round || 0);
	autoCleanOption.value.totalCleared = Number(data.totalCleared || 0);
	autoCleanOption.value.remainingEstimate = Number(data.remainingEstimate || 0);
	autoCleanOption.value.deliveredItemKinds = Number(data.deliveredItemKinds || 0);
	autoCleanOption.value.deliveredGold = Number(data.deliveredGold || 0);
	autoCleanOption.value.errorMessage = data.errorMessage || "";
	autoCleanOption.value.currentQuests = Array.isArray(data.currentQuests) ? data.currentQuests : [];
	autoCleanOption.value.logs = Array.isArray(data.logs) ? data.logs : [];
	if (data.status !== "RUNNING") {
		stopAutoCleanPolling();
		autoCleanOption.value.stopping = false;
	}
};

const pollAutoCleanStatus = async () => {
	const { characNo, jobId } = autoCleanOption.value;
	if (!characNo || !jobId) return;
	try {
		const res = await Request.get(`api/v1/charac/${characNo}/quests/auto-clean/${jobId}`, { timeout: 10000 });
		applyAutoCleanStatus(res.data);
	} catch {
		// keep polling on transient timeout
	}
};

const openAutoCleanModal = (record: any) => {
	stopAutoCleanPolling();
	autoCleanOption.value = {
		open: true,
		starting: false,
		stopping: false,
		characNo: record?.characNo ?? 0,
		characName: record?.characName ?? "",
		jobId: "",
		status: "IDLE",
		phase: "",
		round: 0,
		totalCleared: 0,
		remainingEstimate: 0,
		deliveredItemKinds: 0,
		deliveredGold: 0,
		errorMessage: "",
		currentQuests: [],
		logs: []
	};
};

const startAutoCleanJob = async () => {
	const characNo = autoCleanOption.value.characNo;
	if (!characNo) return;
	autoCleanOption.value.starting = true;
	autoCleanOption.value.errorMessage = "";
	try {
		const res = await Request.post(`api/v1/charac/${characNo}/quests/auto-clean/start`, null, { timeout: 20000 });
		applyAutoCleanStatus(res.data);
		if (res.data?.status === "RUNNING") {
			stopAutoCleanPolling();
			autoCleanTimer = window.setInterval(pollAutoCleanStatus, 600);
		}
	} catch (e: any) {
		autoCleanOption.value.status = "FAILED";
		autoCleanOption.value.errorMessage = e?.message || "启动自动清理失败";
		Message.error(autoCleanOption.value.errorMessage);
	} finally {
		autoCleanOption.value.starting = false;
	}
};

const cancelAutoCleanJob = async () => {
	const { characNo, jobId } = autoCleanOption.value;
	if (!characNo || !jobId) return;
	autoCleanOption.value.stopping = true;
	try {
		const res = await Request.post(`api/v1/charac/${characNo}/quests/auto-clean/${jobId}/cancel`, null, { timeout: 10000 });
		applyAutoCleanStatus(res.data);
	} catch (e: any) {
		autoCleanOption.value.stopping = false;
		Message.error(e?.message || "停止失败");
	}
};

const closeAutoCleanModal = () => {
	stopAutoCleanPolling();
	autoCleanOption.value.open = false;
};

const formatAutoCleanPhase = (phase: string) => {
	switch (phase) {
		case "PREPARING": return "准备中";
		case "SCANNING": return "扫描可接取的普通/主线任务";
		case "ACCEPTING": return "接取任务中（最多 20 个/轮）";
		case "DELIVERING": return "直接下发需求物品/金币";
		case "COMPLETING": return "自动完成并交付任务";
		case "DONE": return "全部完成";
		case "CANCELLED": return "已停止";
		case "FAILED": return "已中止";
		default: return phase || "待启动";
	}
};

const openLevelEdit = (record: any) => {
	levelOption.value = {
		open: true,
		loading: false,
		characNo: record?.characNo ?? 0,
		characName: record?.characName ?? "",
		currentLev: Number(record?.lev ?? 1),
		lev: Number(record?.lev ?? 1)
	};
};

const submitLevelEdit = async () => {
	if (!levelOption.value.characNo) return;
	levelOption.value.loading = true;
	try {
		const response = await Request.put<{ notification: string; lev: number; exp: number }>(
			`api/v1/charac/${levelOption.value.characNo}/level`,
			{lev: levelOption.value.lev},
			{timeout: 20000}
		);
		if (response.data?.notification === "applied") {
			Message.success(`已修改为 ${response.data.lev} 级（经验 ${response.data.exp}），已实时同步至游戏端，无需小退`);
		} else {
			Message.success(`已修改为 ${response.data?.lev ?? levelOption.value.lev} 级并同步经验值（角色离线，已写入数据库）`);
		}
		levelOption.value.open = false;
		search(false);
	} catch (e: any) {
		Message.error(e?.message || "修改等级失败");
	} finally {
		levelOption.value.loading = false;
	}
};

const openPvpEdit = (record: any) => {
	const grade = Number(record?.pvpGrade ?? 0);
	pvpOption.value = {
		open: true,
		loading: false,
		characNo: record?.characNo ?? 0,
		characName: record?.characName ?? "",
		currentGrade: grade,
		pvpGrade: grade
	};
};

const submitPvpEdit = async () => {
	if (!pvpOption.value.characNo) return;
	pvpOption.value.loading = true;
	try {
		const response = await Request.put<{ notification: string; pvpGrade: number; pvpPoint: number }>(
			`api/v1/charac/${pvpOption.value.characNo}/pvpGrade`,
			{pvpGrade: pvpOption.value.pvpGrade},
			{timeout: 20000}
		);
		const label = formatPvpGrade(response.data?.pvpGrade ?? pvpOption.value.pvpGrade);
		if (response.data?.notification === "applied") {
			Message.success(`已修改决斗等级为 ${label}，已实时同步至游戏端，无需小退`);
		} else {
			Message.success(`已修改决斗等级为 ${label}（角色离线，已写入数据库）`);
		}
		pvpOption.value.open = false;
		search(false);
	} catch (e: any) {
		Message.error(e?.message || "修改决斗等级失败");
	} finally {
		pvpOption.value.loading = false;
	}
};

onMounted(() => {
	window.addEventListener("resize", () => {
		windowHeight.value = window.innerHeight - 250;
	});
	loadProgression();
	search();
});

onUnmounted(() => {
	stopAutoCleanPolling();
});
</script>

<template>
	<div class="roles-manager">
		<a-card>
			<a-form layout="inline" :model="searchForm">
				<a-form-item label="账号">
					<a-input placeholder="所属账号" allow-clear v-model="searchForm.account" />
				</a-form-item>
				<a-form-item label="昵称">
					<a-input placeholder="角色名称" allow-clear v-model="searchForm.name" />
				</a-form-item>
				<a-form-item label="等级">
					<a-input-number v-model="searchForm.minLev" :min="1" :max="progression.maxLevel" placeholder="最低等级" style="width: 120px" />
				</a-form-item>
				<a-form-item label="~">
					<a-input-number v-model="searchForm.maxLev" :min="1" :max="progression.maxLevel" placeholder="最高等级" style="width: 120px" />
				</a-form-item>
				<a-form-item label="职业">
					<a-select placeholder="选择职业" style="width: 150px" allow-clear v-model="searchForm.job">
						<a-option label="全部职业" value="" />
						<a-option v-for="(job, index) in jobs" :key="index" :label="job.name" :value="index" />
					</a-select>
				</a-form-item>
				<a-form-item>
					<a-button type="primary" @click="search(true)">查询</a-button>
				</a-form-item>
			</a-form>
		</a-card>

		<a-table
			scrollbar
			:scroll="{ y: windowHeight }"
			style="margin-top: 10px;"
			:data="pageResult.list"
			:loading="loading"
			:pagination="false"
		>
			<template #empty>
				<div style="text-align: center; padding: 20px;">
					暂无数据
				</div>
			</template>
			<template #columns>
				<a-table-column title="ID" data-index="characNo" />
				<a-table-column title="昵称" data-index="characName" />
				<a-table-column title="所属账号" data-index="accountname" />
				<a-table-column title="职业" data-index="job">
					<template #cell="{ record }">
						{{ getJobName(record.job) }}
					</template>
				</a-table-column>
				<a-table-column title="等级" data-index="lev" />
				<a-table-column title="决斗等级" data-index="pvpGrade">
					<template #cell="{ record }">
						{{ formatPvpGrade(record.pvpGrade) }}
					</template>
				</a-table-column>
				<a-table-column title="转职类型" data-index="growType">
					<template #cell="{ record }">
						{{ getGrowTypeName(record.job, record.growType) }}
					</template>
				</a-table-column>
				<a-table-column title="制裁状态" :width="130">
					<template #cell="{ record }">
						<a-tooltip
							v-if="sanctionMap[record.mid]?.count"
							:content="(sanctionMap[record.mid]?.labels || []).join('、') || '账号存在活跃制裁/限制'"
						>
							<a-tag color="red">制裁中 ({{ sanctionMap[record.mid]?.count }})</a-tag>
						</a-tooltip>
						<a-tag v-else color="green">正常</a-tag>
					</template>
				</a-table-column>
				<a-table-column title="操作" :width="140">
					<template #cell="{ record }">
						<a-dropdown>
							<a-button size="small" type="primary">
								操作
							</a-button>
							<template #content>
								<a-doption @click="openEdit(record)">编辑/详情</a-doption>
								<a-doption @click="openLevelEdit(record)">修改等级</a-doption>
								<a-doption @click="openPvpEdit(record)">修改决斗等级</a-doption>
								<a-doption @click="openBuffModal(record)">附加 Buff</a-doption>
								<a-doption @click="openAutoCleanModal(record)">自动清理任务</a-doption>
								<a-doption @click="openInventory(record)">背包管理</a-doption>
								<a-doption @click="openSendMail(record)">发送邮件</a-doption>
								<a-doption @click="overTasks(record.characNo)">完成已接任务</a-doption>
								<a-doption @click="openSanctionModal(record)">制裁 / 解封</a-doption>
							</template>
						</a-dropdown>
					</template>
				</a-table-column>
			</template>
		</a-table>
		<InventoryManager v-model:visible="inventoryVisible" :character="inventoryCharacter" />

		<div style="display: flex; justify-content: flex-end; margin-top: 12px;">
			<a-pagination
				:current="searchForm.pageNum"
				:page-size="searchForm.pageSize"
				:total="pageResult.totalSize"
				show-total
				show-jumper
				show-page-size
				:page-size-options="[10, 20, 50, 100]"
				@change="onPageChange"
				@page-size-change="onPageSizeChange"
			/>
		</div>

		<a-modal
			v-model:visible="editOption.open"
			title="编辑角色属性"
			:width="820"
			:mask-closable="false"
			@ok="submitEdit"
			@cancel="editOption.open = false"
		>
			<div style="margin-bottom: 16px; font-size: 12px; color: #999;">
				PS: 修改角色属性时，请确保当前角色已退出登录，否则修改无效。
			</div>
			<a-form :model="editOption.form" layout="vertical" size="small" class="edit-form">
				<a-row :gutter="16">
					<a-col :span="12">
						<a-form-item label="昵称">
							<a-input v-model="editOption.form.characName" disabled />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="等级">
							<a-input v-model="editOption.form.lev" disabled />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="职业">
							<a-input v-model="editOption.form.job" disabled />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="转职">
							<a-input v-model="editOption.form.growType" disabled />
						</a-form-item>
					</a-col>

					<a-col :span="12">
						<a-form-item label="HP">
							<a-slider v-model="editOption.form.maxHp" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="MP">
							<a-slider v-model="editOption.form.maxMp" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="物攻">
							<a-slider v-model="editOption.form.phyAttack" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="物防">
							<a-slider v-model="editOption.form.phyDefense" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="魔攻">
							<a-slider v-model="editOption.form.magAttack" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="魔防">
							<a-slider v-model="editOption.form.magDefense" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="跳跃">
							<a-slider v-model="editOption.form.jump" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="硬直">
							<a-slider v-model="editOption.form.hitRecovery" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="移速">
							<a-slider v-model="editOption.form.moveSpeed" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="攻速">
							<a-slider v-model="editOption.form.attackSpeed" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
					<a-col :span="12">
						<a-form-item label="施速">
							<a-slider v-model="editOption.form.castSpeed" :min="1" :max="65535" />
						</a-form-item>
					</a-col>
				</a-row>
			</a-form>
		</a-modal>

		<a-modal
			v-model:visible="levelOption.open"
			:title="`修改角色等级: ${levelOption.characName}`"
			:width="440"
			:mask-closable="false"
			:ok-loading="levelOption.loading"
			@ok="submitLevelEdit"
			@cancel="levelOption.open = false"
		>
			<a-form :model="levelOption" layout="vertical" size="small">
				<a-form-item label="当前等级">
					<a-input :model-value="`${levelOption.currentLev} 级`" disabled />
				</a-form-item>
				<a-form-item label="目标等级">
					<a-input-number v-model="levelOption.lev" :min="1" :max="progression.maxLevel" :precision="0" style="width: 100%" />
				</a-form-item>
				<a-form-item label="对应经验值">
					<a-input :model-value="previewExp !== undefined ? String(previewExp) : '提交时由服务端按当前 PVF 经验表计算'" disabled />
				</a-form-item>
			</a-form>
			<div style="font-size: 12px; color: #666;">
				修改等级时会自动同步更新对应经验值；若角色在线且已加载新版游戏端组件，将实时通知客户端更新，无需小退。
			</div>
		</a-modal>

		<a-modal
			v-model:visible="pvpOption.open"
			:title="`修改决斗等级: ${pvpOption.characName}`"
			:width="440"
			:mask-closable="false"
			:ok-loading="pvpOption.loading"
			@ok="submitPvpEdit"
			@cancel="pvpOption.open = false"
		>
			<a-form :model="pvpOption" layout="vertical" size="small">
				<a-form-item label="当前决斗等级">
					<a-input :model-value="formatPvpGrade(pvpOption.currentGrade)" disabled />
				</a-form-item>
				<a-form-item label="目标决斗等级">
					<a-select v-model="pvpOption.pvpGrade" style="width: 100%">
						<a-option
							v-for="item in progression.pvpGrades"
							:key="item.grade"
							:value="item.grade"
							:label="`${item.name} (${item.grade})`"
						/>
					</a-select>
				</a-form-item>
				<a-form-item label="同步决斗胜点">
					<a-input :model-value="previewPvpPoint !== undefined ? String(previewPvpPoint) : '提交时由服务端按决斗表同步'" disabled />
				</a-form-item>
			</a-form>
			<div style="font-size: 12px; color: #666;">
				修改决斗等级时会同步写入匹配段位的决斗胜点；若角色在线且已加载新版游戏端组件，将实时推送更新，无需小退。
			</div>
		</a-modal>

		<a-modal
			v-model:visible="sendMailOption.open"
			:title="`发送邮件到: ${sendMailOption.receiveCharacName}`"
			:width="720"
			:mask-closable="false"
			@ok="submitSendMail"
			@cancel="sendMailOption.open = false"
		>
			<a-form :model="mailForm" layout="vertical" size="small" class="mail-form">
				<a-row :gutter="16">
					<a-col :span="24">
            <div class="mail-item-row">
              <a-form-item label="发件人" style="flex: 1">
                <a-input v-model="mailForm.sendCharacName" disabled />
              </a-form-item>
              <a-form-item label="金币数量" style="width: 160px">
                <a-input-number v-model="mailForm.gold" :min="0" :max="10000000000" style="width: 100%" />
              </a-form-item>
            </div>
					</a-col>
					<a-col :span="24">
            <div class="mail-item-row">
              <a-form-item label="物品名称" style="flex: 1">
                <ItemPicker v-model="mailForm.item" style="width: 100%;" @change="mailForm.itemId = $event?.id ?? undefined" />
              </a-form-item>
              <a-form-item label="物品 ID" style="width: 160px">
                <a-input-number v-model="mailForm.itemId" :min="1" :max="2147483647" :precision="0" placeholder="可直接输入" @change="mailForm.item && mailForm.item.id !== $event && (mailForm.item = null)" />
              </a-form-item>
              <a-form-item label="物品数量" style="width: 160px">
                <a-input-number v-model="mailForm.addInfo" :min="1" :max="100000" />
              </a-form-item>
            </div>
					</a-col>
					<a-col :span="24"><span class="mail-tip">没有 PVF 物品列表时，可直接输入物品 ID。</span></a-col>
					<a-col :span="6">
						<a-form-item label="强化等级">
							<a-input-number v-model="mailForm.upgrade" :min="0" :max="31" style="width: 100%" />
						</a-form-item>
					</a-col>
					<a-col :span="6">
						<a-form-item label="锻造等级">
							<a-input-number v-model="mailForm.seperateUpgrade" :min="0" :max="31" style="width: 100%" />
						</a-form-item>
					</a-col>
          <a-col :span="6">
            <a-form-item label="增幅属性">
              <a-select v-model="mailForm.amplifyOption" placeholder="请选择属性" allow-clear style="flex: 1">
                <a-option label="体力" :value="1" />
                <a-option label="精神" :value="2" />
                <a-option label="力量" :value="3" />
                <a-option label="智力" :value="4" />
              </a-select>
            </a-form-item>
          </a-col>
          <a-col :span="6">
            <a-form-item label="增幅值">
              <a-input-number v-model="mailForm.amplifyValue" :min="0" :max="65535" style="width: 160px" />
            </a-form-item>
          </a-col>
					<a-col :span="24">
						<a-form-item label="是否封装">
							<div class="mail-seal-row">
								<a-switch v-model="mailForm.sealFlag" />
								<span class="mail-tip">注意: 史诗装备 (即：所有金色名称的物品) 不可封装，否则引起游戏崩溃</span>
							</div>
						</a-form-item>
					</a-col>
				</a-row>
			</a-form>
		</a-modal>

		<a-modal
			v-model:visible="buffOption.open"
			:title="`附加角色 Buff (在线): ${buffOption.characName}`"
			:width="780"
			:mask-closable="false"
			:ok-loading="buffOption.loading"
			:ok-text="buffTab === 'custom' ? '应用自定义 Buff' : '立即附加'"
			@ok="onBuffOk"
			@cancel="buffOption.open = false"
		>
			<a-tabs v-model:active-key="buffTab" class="buff-tabs">
			<a-tab-pane key="pvf" title="PVF 道具 Buff">
			<div class="buff-toolbar">
				<a-input-search v-model="buffOption.keyword" placeholder="搜索 Buff 名称、效果或道具 ID" allow-clear style="width: 260px" />
				<a-select v-model="buffOption.category" style="width: 130px">
					<a-option value="全部" label="全部分类" />
					<a-option value="战斗属性" label="战斗属性" />
					<a-option value="经验加成" label="经验加成" />
					<a-option value="功能增益" label="功能增益" />
					<a-option value="综合增益" label="综合增益" />
				</a-select>
				<div class="buff-duration-preset">
					<span>统一时长(秒):</span>
					<a-input-number
						:model-value="buffOption.globalDurationSeconds"
						@change="(val: any) => applyGlobalBuffDuration(Number(val || 60))"
						:min="1"
						:max="2592000"
						:precision="0"
						size="small"
						style="width: 110px"
					/>
					<a-button size="mini" @click="applyGlobalBuffDuration(300)">5分</a-button>
					<a-button size="mini" @click="applyGlobalBuffDuration(1800)">30分</a-button>
					<a-button size="mini" @click="applyGlobalBuffDuration(3600)">1小时</a-button>
					<a-button size="mini" @click="applyGlobalBuffDuration(86400)">24小时</a-button>
				</div>
			</div>
			<a-spin :loading="buffOption.loadingList" style="width: 100%">
				<div class="buff-list">
					<div
						v-for="item in filteredBuffCatalog"
						:key="item.itemId"
						class="buff-item"
						:class="{ selected: buffOption.selectedIds.includes(item.itemId) }"
						@click="toggleBuffSelection(item.itemId, !buffOption.selectedIds.includes(item.itemId))"
					>
						<div class="buff-item-main">
							<a-checkbox
								:model-value="buffOption.selectedIds.includes(item.itemId)"
								@click.stop
								@change="(val: any) => toggleBuffSelection(item.itemId, !!val)"
							/>
							<div class="buff-item-text">
								<div class="buff-item-title">
									<span class="buff-name">{{ item.name }}</span>
									<a-tag size="small" color="arcoblue">{{ item.category }}</a-tag>
									<span class="buff-id">#{{ item.itemId }}</span>
								</div>
								<div class="buff-effect">{{ item.effect }}</div>
							</div>
						</div>
						<div class="buff-item-duration" @click.stop>
							<span>时长(秒)</span>
							<a-input-number
								v-model="buffOption.durations[item.itemId]"
								:min="1"
								:max="2592000"
								:precision="0"
								size="small"
								style="width: 105px"
							/>
						</div>
					</div>
					<a-empty v-if="filteredBuffCatalog.length === 0" description="未找到匹配的 Buff" />
				</div>
			</a-spin>
			<div style="margin-top: 10px; font-size: 12px; color: #666;">
				已选择 <b>{{ buffOption.selectedIds.length }}</b> 个 Buff（要求角色当前在线，生效后立即推送到客户端 Buff 栏）。
			</div>
			</a-tab-pane>
			<a-tab-pane key="custom" title="自定义 Buff（服务端数值）">
				<a-spin :loading="customBuff.loading" style="width: 100%">
					<div class="custom-buff-note">
						自定义数值由游戏服务端直接计算，不依赖 PVF 消耗品；要求角色当前在线。
					</div>

					<div class="custom-buff-card" :class="{ active: customBuff.expEnabled }">
						<div class="custom-buff-head">
							<a-switch v-model="customBuff.expEnabled" />
							<span class="custom-buff-title">经验倍率</span>
							<a-tag size="small" color="arcoblue">地下城通关经验</a-tag>
						</div>
						<div class="custom-buff-desc">{{ customBuff.expDesc }}</div>
						<div v-if="customBuff.expEnabled" class="custom-buff-body">
							<div class="custom-buff-row">
								<span class="custom-buff-label">倍率</span>
								<a-button
									v-for="preset in customBuff.expPresets"
									:key="preset"
									size="mini"
									:type="customBuff.expMultiplier === preset ? 'primary' : 'outline'"
									@click="customBuff.expMultiplier = preset"
								>×{{ preset }}</a-button>
								<a-input-number
									v-model="customBuff.expMultiplier"
									:min="customBuff.expMin"
									:max="customBuff.expMax"
									:step="0.1"
									:precision="1"
									size="small"
									style="width: 110px"
								/>
							</div>
							<div class="custom-buff-row">
								<span class="custom-buff-label">时长(秒)</span>
								<a-input-number v-model="customBuff.expDuration" :min="1" :max="2592000" :precision="0" size="small" style="width: 120px" />
								<a-button size="mini" @click="customBuff.expDuration = 1800">30分</a-button>
								<a-button size="mini" @click="customBuff.expDuration = 3600">1小时</a-button>
								<a-button size="mini" @click="customBuff.expDuration = 86400">24小时</a-button>
							</div>
						</div>
					</div>

					<div class="custom-buff-card" :class="{ active: customBuff.luckEnabled }">
						<div class="custom-buff-head">
							<a-switch v-model="customBuff.luckEnabled" />
							<span class="custom-buff-title">掉落品质（幸运点）</span>
							<a-tag size="small" color="orangered">稀有 / 传说掉落几率</a-tag>
						</div>
						<div class="custom-buff-desc">{{ customBuff.luckDesc }}</div>
						<div v-if="customBuff.luckEnabled" class="custom-buff-body">
							<div class="custom-buff-row">
								<span class="custom-buff-label">档位</span>
								<a-button
									v-for="tier in luckPresetTiers"
									:key="tier.min"
									size="mini"
									:type="customBuff.luckPoint === tier.min ? 'primary' : 'outline'"
									@click="customBuff.luckPoint = tier.min"
								>×{{ tier.multiplier }}</a-button>
							</div>
							<div class="custom-buff-row">
								<span class="custom-buff-label">幸运点</span>
								<a-input-number
									v-model="customBuff.luckPoint"
									:min="customBuff.luckMin"
									:max="customBuff.luckMax"
									:step="100"
									:precision="0"
									size="small"
									style="width: 120px"
								/>
								<a-tag size="small">当前档位 {{ luckMultiplierText }}</a-tag>
							</div>
							<div class="custom-buff-row">
								<span class="custom-buff-label">时长(秒)</span>
								<a-input-number v-model="customBuff.luckDuration" :min="0" :max="2592000" :precision="0" size="small" style="width: 120px" />
								<a-button size="mini" @click="customBuff.luckDuration = 0">仅一次</a-button>
								<a-button size="mini" @click="customBuff.luckDuration = 1800">30分</a-button>
								<a-button size="mini" @click="customBuff.luckDuration = 3600">1小时</a-button>
								<a-button size="mini" @click="customBuff.luckDuration = 86400">24小时</a-button>
							</div>
						</div>
					</div>

					<a-alert v-if="customBuff.unsupported" type="warning" class="custom-buff-alert">
						{{ customBuff.unsupported }}
					</a-alert>
				</a-spin>
			</a-tab-pane>
			</a-tabs>
		</a-modal>

		<a-modal
			v-model:visible="autoCleanOption.open"
			:title="`自动清理任务 (普通 + 主线): ${autoCleanOption.characName}`"
			:width="760"
			:mask-closable="false"
			@cancel="closeAutoCleanModal"
		>
			<div class="autoclean-banner">
				<div>仅清理 <b>普通任务</b> 和 <b>主线任务</b>（要求角色必须在线），每轮最多接取并处理 20 个任务；收集类任务直接下发所需物品/金币（不走邮件），循环直到全部清空。</div>
			</div>
			<div class="autoclean-stats">
				<div class="stat-box">
					<div class="stat-label">运行状态</div>
					<div class="stat-val">{{ formatAutoCleanPhase(autoCleanOption.phase) }}</div>
				</div>
				<div class="stat-box">
					<div class="stat-label">当前轮次</div>
					<div class="stat-val">第 {{ autoCleanOption.round }} 轮</div>
				</div>
				<div class="stat-box">
					<div class="stat-label">累计已清理</div>
					<div class="stat-val">{{ autoCleanOption.totalCleared }} 个</div>
				</div>
				<div class="stat-box">
					<div class="stat-label">本轮待清/剩余</div>
					<div class="stat-val">{{ autoCleanOption.remainingEstimate }} 个</div>
				</div>
				<div class="stat-box">
					<div class="stat-label">直接下发物品/金币</div>
					<div class="stat-val">{{ autoCleanOption.deliveredItemKinds }} 项 / {{ autoCleanOption.deliveredGold }}</div>
				</div>
			</div>

			<a-alert v-if="autoCleanOption.errorMessage" type="error" style="margin-bottom: 10px;">
				{{ autoCleanOption.errorMessage }}
			</a-alert>
			<a-alert v-else-if="autoCleanOption.status === 'COMPLETED'" type="success" style="margin-bottom: 10px;">
				全部可接取的普通任务与主线任务已清理完成，共清理 {{ autoCleanOption.totalCleared }} 个任务。
			</a-alert>

			<div class="autoclean-section-title">本轮正在处理的任务（{{ autoCleanOption.currentQuests.length }} / 20）</div>
			<div class="autoclean-quests">
				<a-tag
					v-for="q in autoCleanOption.currentQuests"
					:key="q.id"
					:color="q.grade === '主线' ? 'orange' : 'blue'"
					style="margin: 3px;"
				>
					[{{ q.grade }}] {{ q.name }} (#{{ q.id }})
				</a-tag>
				<span v-if="autoCleanOption.currentQuests.length === 0" style="color: #999; font-size: 12px;">
					{{ autoCleanOption.status === 'RUNNING' ? '正在扫描下一批任务...' : '暂无进行中的任务' }}
				</span>
			</div>

			<div class="autoclean-section-title">实时执行日志</div>
			<div class="autoclean-logs">
				<div v-for="(line, idx) in autoCleanOption.logs" :key="idx" class="autoclean-log-line">{{ line }}</div>
				<div v-if="autoCleanOption.logs.length === 0" style="color: #999; font-size: 12px;">
					点击下方“开始自动清理”启动任务。
				</div>
			</div>

			<template #footer>
				<a-space>
					<a-button @click="closeAutoCleanModal">关闭窗口</a-button>
					<a-button
						v-if="autoCleanOption.status === 'RUNNING'"
						status="danger"
						:loading="autoCleanOption.stopping"
						@click="cancelAutoCleanJob"
					>
						停止清理
					</a-button>
					<a-button
						v-else
						type="primary"
						:loading="autoCleanOption.starting"
						@click="startAutoCleanJob"
					>
						{{ autoCleanOption.status === 'IDLE' ? '开始自动清理' : '重新扫描并清理' }}
					</a-button>
				</a-space>
			</template>
		</a-modal>

		<SanctionModal
			v-model:visible="sanctionTarget.visible"
			:m-id="sanctionTarget.mId"
			:accountname="sanctionTarget.accountname"
			:charac-no="sanctionTarget.characNo"
			:charac-name="sanctionTarget.characName"
			@changed="search(false)"
		/>
	</div>
</template>

<style scoped lang="less">
.roles-manager {
	padding: 18px 20px;
}

.edit-form :deep(.arco-form-item) {
	margin-bottom: 8px;
}

.edit-form :deep(.arco-form-item-label) {
	padding-bottom: 4px;
}

.mail-form :deep(.arco-form-item) {
	margin-bottom: 10px;
}

.mail-item-row,
.mail-amplify-row {
	display: flex;
	gap: 10px;
	align-items: center;
}

.mail-seal-row {
	display: flex;
	align-items: center;
	gap: 12px;
}

.mail-tip {
	color: #ef4444;
	font-size: 12px;
}

.buff-toolbar {
	display: flex;
	flex-wrap: wrap;
	align-items: center;
	gap: 8px;
	margin-bottom: 10px;
}

.custom-buff-note {
	font-size: 12px;
	color: #4e5969;
	background: #f7f8fa;
	border-radius: 6px;
	padding: 8px 12px;
	margin-bottom: 10px;
}

.custom-buff-card {
	border: 1px solid #e5e7eb;
	border-radius: 10px;
	padding: 12px 14px;
	margin-bottom: 10px;
	transition: border-color 0.16s ease, background-color 0.16s ease;
}

.custom-buff-card.active {
	border-color: #94bfff;
	background: #f5f9ff;
}

.custom-buff-head {
	display: flex;
	align-items: center;
	gap: 10px;
}

.custom-buff-title {
	font-weight: 600;
	color: #1d2129;
}

.custom-buff-desc {
	font-size: 12px;
	color: #4e5969;
	margin-top: 6px;
	line-height: 1.6;
}

.custom-buff-body {
	margin-top: 10px;
	display: flex;
	flex-direction: column;
	gap: 8px;
}

.custom-buff-row {
	display: flex;
	flex-wrap: wrap;
	align-items: center;
	gap: 6px;
}

.custom-buff-label {
	width: 62px;
	font-size: 12px;
	color: #4e5969;
}

.custom-buff-alert {
	margin-top: 4px;
}

.buff-duration-preset {
	display: flex;
	align-items: center;
	gap: 6px;
	font-size: 12px;
	color: #555;
}

.buff-list {
	max-height: 380px;
	overflow-y: auto;
	border: 1px solid #e5e7eb;
	border-radius: 6px;
	padding: 6px;
}

.buff-item {
	display: flex;
	justify-content: space-between;
	align-items: center;
	gap: 10px;
	padding: 8px 10px;
	border-radius: 6px;
	cursor: pointer;
	border: 1px solid transparent;
}

.buff-item:hover {
	background: #f7f8fa;
}

.buff-item.selected {
	background: #eef5ff;
	border-color: #94bfff;
}

.buff-item-main {
	display: flex;
	align-items: flex-start;
	gap: 10px;
	flex: 1;
	min-width: 0;
}

.buff-item-title {
	display: flex;
	align-items: center;
	gap: 6px;
	flex-wrap: wrap;
}

.buff-name {
	font-weight: 600;
	color: #1d2129;
}

.buff-id {
	font-size: 12px;
	color: #86909c;
}

.buff-effect {
	font-size: 12px;
	color: #4e5969;
	margin-top: 2px;
}

.buff-item-duration {
	display: flex;
	align-items: center;
	gap: 6px;
	font-size: 12px;
	color: #4e5969;
	flex-shrink: 0;
}

.autoclean-banner {
	font-size: 12px;
	color: #4e5969;
	background: #f7f8fa;
	border-radius: 6px;
	padding: 8px 12px;
	margin-bottom: 10px;
}

.autoclean-stats {
	display: grid;
	grid-template-columns: repeat(5, minmax(0, 1fr));
	gap: 8px;
	margin-bottom: 10px;
}

.stat-box {
	background: #f9fafb;
	border: 1px solid #e5e7eb;
	border-radius: 6px;
	padding: 8px 10px;
}

.stat-label {
	font-size: 11px;
	color: #86909c;
}

.stat-val {
	font-size: 13px;
	font-weight: 600;
	color: #1d2129;
	margin-top: 2px;
}

.autoclean-section-title {
	font-size: 12px;
	font-weight: 600;
	color: #1d2129;
	margin: 8px 0 6px;
}

.autoclean-quests {
	min-height: 52px;
	max-height: 110px;
	overflow-y: auto;
	border: 1px solid #e5e7eb;
	border-radius: 6px;
	padding: 6px;
	background: #fafafa;
}

.autoclean-logs {
	height: 180px;
	overflow-y: auto;
	border: 1px solid #e5e7eb;
	border-radius: 6px;
	padding: 8px 10px;
	background: #111827;
	color: #e5e7eb;
	font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
	font-size: 12px;
	line-height: 1.5;
}

.autoclean-log-line {
	white-space: pre-wrap;
	word-break: break-all;
}
</style>
