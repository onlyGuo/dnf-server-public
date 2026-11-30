<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import Request from '../../../api/Request';
import { Message, Modal } from '@arco-design/web-vue';
import ItemImg from '../../../components/ItemImg.vue';
import NpkIconPickerModal from './NpkIconPickerModal.vue';
import { runPvfSse } from './pvfSse';
import {
  ACTIVE_STATUS_OPTIONS,
  ARMOR_SUB_TYPE_OPTIONS,
  ATTACH_TYPE_OPTIONS,
  EQUIPMENT_TYPE_OPTIONS,
  GROUP_LABELS,
  MOVE_WAV_OPTIONS,
  RARITY_OPTIONS,
  SKILL_DATA_INDEX_OPTIONS,
  SKILL_DATA_KIND_OPTIONS,
  SKILL_DATA_SCOPE_OPTIONS,
  SKILL_DATA_UNIT_OPTIONS,
  STACKABLE_TYPE_OPTIONS,
  STAT_CHANGE_KEY_OPTIONS,
  TRIGGER_EFFECT_OPTIONS,
  TRIGGER_TARGET_OPTIONS,
  TRIGGER_WHEN_OPTIONS,
  USABLE_JOB_OPTIONS,
  USE_WAV_OPTIONS,
  WEAPON_TYPE_OPTIONS,
  findTagMeta,
  getItemGroupOptions,
  getTagsForScope,
} from './pvfTagCatalog';

export interface PvfValueDto {
  type: number; // 2=int, 4=float, 7=string
  value: any;
}
export interface PvfTagDto {
  tag: string;
  values: PvfValueDto[];
}

const props = defineProps<{
  visible: boolean;
  mode: 'create' | 'edit' | 'copy';
  kind: 'equipment' | 'stackable';
  itemId?: number;
}>();

const emit = defineEmits<{
  (e: 'update:visible', v: boolean): void;
  (e: 'saved', res: any): void;
}>();

const loading = ref(false);
const saving = ref(false);
const activeTab = ref('basic');

const formKind = ref<'equipment' | 'stackable'>('equipment');
const itemId = ref<number>(100001);
const scriptPath = ref('');
const rawTags = ref<PvfTagDto[]>([]);
const selectedNewTag = ref('');
const animPresets = reactive<{
  layScripts: string[];
  titleAnis: string[];
  animationJobs: string[];
}>({
  layScripts: [],
  titleAnis: [],
  animationJobs: [],
});
interface SkillCatalogEntry {
  id: number;
  name: string;
  levelSlots?: Record<string, string>;
  staticSlots?: Record<string, string>;
}
const skillsByJob = ref<Record<string, SkillCatalogEntry[]>>({});

// 图标选择器
const iconPickerVisible = ref(false);
const iconPickerTarget = ref<'icon' | 'iconMark' | 'fieldImage'>('icon');
const iconPickerInitPath = ref('');
const iconPickerInitIndex = ref(0);

// ========== 图形化表单状态 ==========
const basic = reactive({
  name: '',
  name2: '',
  rarity: 0,
  grade: 1,
  minimumLevel: 1,
  maximumLevel: 0,
  attachType: '[free]',
  usableJobs: ['[all]'] as string[],
  subCategory: '[weapon]',
  subCategorySlot: 19,
  subType: 0,
  itemGroupName: '',
  weight: 100,
  durability: 35,
  stackLimit: 1000,
  price: 1000,
  repairPrice: 0,
  value: 100,
  coolTime: 0,
  cooltimeGroup: 0,
  possibleKiriProtect: false,
  basicExplain: '',
  detailExplain: '',
  explain: '',
  flavorText: '',
  moveWav: '',
  useWav: '',
});

const icons = reactive({
  iconPath: '',
  iconIndex: 0,
  iconMarkPath: '',
  iconMarkIndex: 0,
  fieldImagePath: '',
  fieldImageIndex: 0,
});

interface WeaponAnimGroup {
  animationJob: string;
  variation0: number;
  variation1: number;
  layers: { id: number; name: string }[];
  aniScript: string;
}
const weaponAnims = ref<WeaponAnimGroup[]>([]);
const titleCustomAnim = ref('');

const stats = reactive({
  eqPhyAtkMin: 0,
  eqPhyAtkMax: 0,
  eqMagAtkMin: 0,
  eqMagAtkMax: 0,
  sepAtkMin: 0,
  sepAtkMax: 0,
  eqPhyDefMin: 0,
  eqPhyDefMax: 0,
  eqMagDefMin: 0,
  eqMagDefMax: 0,
  str: 0,
  intel: 0,
  vit: 0,
  spr: 0,
  hpMax: 0,
  mpMax: 0,
  hpRegen: 0,
  mpRegen: 0,
  attackSpeed: 0,
  castSpeed: 0,
  moveSpeed: 0,
  roomMoveSpeedRate: 0,
  phyCrit: 0,
  magCrit: 0,
  stuck: 0,
  stuckRes: 0,
  hitRecovery: 0,
  jumpPower: 0,
  inventoryLimit: 0,
  antiEvil: 0,
  fireElem: false,
  waterElem: false,
  lightElem: false,
  darkElem: false,
  fireAtk: 0,
  waterAtk: 0,
  lightAtk: 0,
  darkAtk: 0,
  allElemAtk: 0,
  fireRes: 0,
  waterRes: 0,
  lightRes: 0,
  darkRes: 0,
  allElemRes: 0,
  allStatusRes: 0,
  blindRes: 0,
  lightningRes: 0,
  burnRes: 0,
  freezeRes: 0,
  holdRes: 0,
  sleepRes: 0,
  bleedingRes: 0,
  confuseRes: 0,
  curseRes: 0,
  stoneRes: 0,
});

const stackEffect = reactive({
  hpRecoveryVal: 0,
  hpRecoveryDur: 0,
  hpRecoveryMode: '%',
  hpRecoveryTarget: 'myself',
  mpRecoveryVal: 0,
  mpRecoveryDur: 0,
  mpRecoveryMode: '%',
  mpRecoveryTarget: 'myself',
  activeStatusRecovery: '',
  activeStatusLevel: 999,
  activeStatusTarget: 'myself',
  statChanges: [] as { stat: string; unit: '+' | '%'; val: number }[],
  statChangeDuration: 0,
  effectMaintenance: 0,
  expBonusRate: 0,
  pcExpBonusRate: 0,
  consumeItem: false,
  expirationDate: 0,
  usablePeriod: 0,
  needMaterials: [] as { itemId: number; count: number }[],
});

interface SkillLevelUpRule {
  job: string;
  skillId: number;
  delta: number;
}
interface SkillDataUpRule {
  job: string;
  skillId: number;
  scope: string;
  targetKind: string;
  dataIndex: number;
  unit: string;
  pct: number;
}
interface TriggerActionRule {
  kind: 'stat' | 'add absolute damage' | 'increase damage' | 'increase critical damage' | 'active status' | 'restore' | 'skill cooltime reset';
  statKey: string;
  val: number;
  statusName: string;
  statusLevel: number;
  statusProb: number;
  restoreType: 'hp' | 'mp';
  resetJob: string;
  resetSkillId: number;
}
interface TriggerRule {
  when: 'attack success' | 'hit' | 'casting' | 'time';
  timeIntervalMs: number;
  cooltimeMs: number;
  probability: number;
  durationMs: number;
  target: 'myself' | 'enemy';
  actions: TriggerActionRule[];
}

const skillLevelUps = ref<SkillLevelUpRule[]>([]);
const skillDataUps = ref<SkillDataUpRule[]>([]);
const triggerRules = ref<TriggerRule[]>([]);

// ========== 类型联动计算属性 ==========
const isWeapon = computed(() => formKind.value === 'equipment' && basic.subCategory === '[weapon]');
const isTitle = computed(() => formKind.value === 'equipment' && basic.subCategory === '[title name]');
const isAvatar = computed(() => formKind.value === 'equipment' && basic.subCategory.includes('avatar'));
const isArmor = computed(
  () =>
    formKind.value === 'equipment' &&
    ['[coat]', '[pants]', '[shoulder]', '[waist]', '[shoes]'].includes(basic.subCategory)
);
const isWaste = computed(
  () => formKind.value === 'stackable' && (basic.subCategory === '[waste]' || basic.subCategory === '[throw]')
);
const scopedTagGroups = computed(() => getTagsForScope(formKind.value, basic.subCategory));
const itemGroupOptions = computed(() => getItemGroupOptions(formKind.value, basic.subCategory));
const selectedWeaponKey = computed({
  get: () => {
    const matched = WEAPON_TYPE_OPTIONS.find(
      (w) => w.subType === basic.subType && w.group === basic.itemGroupName && basic.usableJobs.includes(w.job)
    ) || WEAPON_TYPE_OPTIONS.find((w) => w.group === basic.itemGroupName);
    return matched ? matched.key : '';
  },
  set: (key: string) => {
    const found = WEAPON_TYPE_OPTIONS.find((w) => w.key === key);
    if (found) {
      basic.subType = found.subType;
      basic.itemGroupName = found.group;
      if (basic.usableJobs.length === 0 || (basic.usableJobs.length === 1 && basic.usableJobs[0] === '[all]')) {
        basic.usableJobs = [found.job];
      }
    }
  },
});

const getSkillOptionsForJob = (job: string) => {
  const list = skillsByJob.value[job] || [];
  return list.map((s) => ({ label: `${s.name} (ID: ${s.id})`, value: s.id }));
};

const getSkillDataIndexOptions = (job: string, skillId: number, targetKind: string) => {
  const list = skillsByJob.value[job] || [];
  const sk = list.find((item) => item.id === skillId);
  const map = targetKind === '[static]' ? sk?.staticSlots : sk?.levelSlots;
  const opts: { label: string; value: number }[] = [];
  const used = new Set<number>();
  if (map) {
    for (const [k, label] of Object.entries(map)) {
      const idx = Number(k);
      if (Number.isFinite(idx)) {
        opts.push({ label: `${idx} - ${label}`, value: idx });
        used.add(idx);
      }
    }
    opts.sort((a, b) => a.value - b.value);
  }
  for (const base of SKILL_DATA_INDEX_OPTIONS) {
    if (!used.has(base.value)) {
      opts.push(base);
    }
  }
  return opts;
};

const modalTitle = computed(() => {
  if (props.mode === 'create') return '新增 PVF 物品';
  if (props.mode === 'copy') return `复制 PVF 物品 #${props.itemId} → 新 ID #${itemId.value}`;
  return `编辑 PVF 物品 #${itemId.value}`;
});

// ========== 标签解析与回写 ==========
const findTag = (name: string): PvfTagDto | undefined =>
  rawTags.value.find((t) => t.tag.toLowerCase() === name.toLowerCase());

const strAt = (tag: PvfTagDto | undefined, idx = 0, fallback = ''): string => {
  const v = tag?.values?.[idx]?.value;
  return v !== undefined && v !== null ? String(v) : fallback;
};

const numAt = (tag: PvfTagDto | undefined, idx = 0, fallback = 0): number => {
  const v = Number(tag?.values?.[idx]?.value);
  return Number.isFinite(v) ? v : fallback;
};

const resetFormState = () => {
  Object.assign(basic, {
    name: '',
    name2: '',
    rarity: 0,
    grade: 1,
    minimumLevel: 1,
    maximumLevel: 0,
    attachType: '[free]',
    usableJobs: ['[all]'],
    subCategory: formKind.value === 'equipment' ? '[weapon]' : '[waste]',
    subCategorySlot: formKind.value === 'equipment' ? 19 : 0,
    subType: 0,
    itemGroupName: '',
    weight: 100,
    durability: 35,
    stackLimit: 1000,
    price: 1000,
    repairPrice: 0,
    value: 100,
    coolTime: 0,
    cooltimeGroup: 0,
    possibleKiriProtect: false,
    basicExplain: '',
    detailExplain: '',
    explain: '',
    flavorText: '',
    moveWav: '',
    useWav: '',
  });
  Object.assign(icons, {
    iconPath: '',
    iconIndex: 0,
    iconMarkPath: '',
    iconMarkIndex: 0,
    fieldImagePath: '',
    fieldImageIndex: 0,
  });
  weaponAnims.value = [];
  titleCustomAnim.value = '';
  skillLevelUps.value = [];
  skillDataUps.value = [];
  triggerRules.value = [];
  Object.assign(stats, {
    eqPhyAtkMin: 0, eqPhyAtkMax: 0, eqMagAtkMin: 0, eqMagAtkMax: 0,
    sepAtkMin: 0, sepAtkMax: 0, eqPhyDefMin: 0, eqPhyDefMax: 0, eqMagDefMin: 0, eqMagDefMax: 0,
    str: 0, intel: 0, vit: 0, spr: 0, hpMax: 0, mpMax: 0, hpRegen: 0, mpRegen: 0,
    attackSpeed: 0, castSpeed: 0, moveSpeed: 0, roomMoveSpeedRate: 0,
    phyCrit: 0, magCrit: 0, stuck: 0, stuckRes: 0, hitRecovery: 0, jumpPower: 0,
    inventoryLimit: 0, antiEvil: 0,
    fireElem: false, waterElem: false, lightElem: false, darkElem: false,
    fireAtk: 0, waterAtk: 0, lightAtk: 0, darkAtk: 0, allElemAtk: 0,
    fireRes: 0, waterRes: 0, lightRes: 0, darkRes: 0, allElemRes: 0,
    allStatusRes: 0, blindRes: 0, lightningRes: 0, burnRes: 0, freezeRes: 0,
    holdRes: 0, sleepRes: 0, bleedingRes: 0, confuseRes: 0, curseRes: 0, stoneRes: 0,
  });
  Object.assign(stackEffect, {
    hpRecoveryVal: 0, hpRecoveryDur: 0, hpRecoveryMode: '%', hpRecoveryTarget: 'myself',
    mpRecoveryVal: 0, mpRecoveryDur: 0, mpRecoveryMode: '%', mpRecoveryTarget: 'myself',
    activeStatusRecovery: '',
    activeStatusLevel: 999,
    activeStatusTarget: 'myself',
    statChanges: [],
    statChangeDuration: 0,
    effectMaintenance: 0,
    expBonusRate: 0,
    pcExpBonusRate: 0,
    consumeItem: false,
    expirationDate: 0,
    usablePeriod: 0,
    needMaterials: [],
  });
};

const hydrateFromTags = () => {
  resetFormState();
  basic.name = strAt(findTag('name'));
  basic.name2 = strAt(findTag('name2'));
  basic.rarity = numAt(findTag('rarity'), 0, 0);
  basic.grade = numAt(findTag('grade'), 0, 1);
  basic.minimumLevel = numAt(findTag('minimum level'), 0, 1);
  basic.maximumLevel = numAt(findTag('maximum level'), 0, 0);
  basic.attachType = strAt(findTag('attach type'), 0, '[free]');

  const jobsTag = findTag('usable job');
  if (jobsTag && jobsTag.values.length > 0) {
    basic.usableJobs = jobsTag.values.map((v) => String(v.value));
  }

  if (formKind.value === 'equipment') {
    const eqTypeTag = findTag('equipment type');
    if (eqTypeTag) {
      basic.subCategory = strAt(eqTypeTag, 0, '[weapon]');
      basic.subCategorySlot = numAt(eqTypeTag, 1, 19);
    }
  } else {
    const stTypeTag = findTag('stackable type');
    if (stTypeTag) {
      basic.subCategory = strAt(stTypeTag, 0, '[waste]');
      basic.subCategorySlot = numAt(stTypeTag, 1, 0);
    }
  }

  basic.subType = numAt(findTag('sub type'), 0, 0);
  basic.itemGroupName = strAt(findTag('item group name'));
  basic.weight = numAt(findTag('weight'), 0, 100);
  basic.durability = numAt(findTag('durability'), 0, 35);
  basic.stackLimit = numAt(findTag('stack limit'), 0, 1000);
  basic.price = numAt(findTag('price'), 0, 0);
  basic.repairPrice = numAt(findTag('repair price'), 0, 0);
  basic.value = numAt(findTag('value'), 0, 0);
  basic.coolTime = numAt(findTag('cool time'), 0, 0);
  basic.cooltimeGroup = numAt(findTag('cooltime group'), 0, 0);
  basic.possibleKiriProtect = numAt(findTag('possible kiri protect'), 0, 0) === 1;
  basic.basicExplain = strAt(findTag('basic explain')).replace(/\\n/g, '\n').replace(/%%/g, '%');
  basic.detailExplain = strAt(findTag('detail explain')).replace(/\\n/g, '\n').replace(/%%/g, '%');
  basic.explain = strAt(findTag('explain')).replace(/\\n/g, '\n').replace(/%%/g, '%');
  basic.flavorText = strAt(findTag('flavor text')).replace(/\\n/g, '\n').replace(/%%/g, '%');
  basic.moveWav = strAt(findTag('move wav'));
  basic.useWav = strAt(findTag('use wav'));

  const iconTag = findTag('icon');
  if (iconTag) {
    icons.iconPath = strAt(iconTag, 0);
    icons.iconIndex = numAt(iconTag, 1, 0);
  }
  const markTag = findTag('icon mark');
  if (markTag) {
    icons.iconMarkPath = strAt(markTag, 0);
    icons.iconMarkIndex = numAt(markTag, 1, 0);
  }
  const fieldTag = findTag('field image');
  if (fieldTag) {
    icons.fieldImagePath = strAt(fieldTag, 0);
    icons.fieldImageIndex = numAt(fieldTag, 1, 0);
  }

  const groups: WeaponAnimGroup[] = [];
  let curGroup: WeaponAnimGroup | null = null;
  for (const t of rawTags.value) {
    const k = t.tag.toLowerCase();
    if (k === 'animation job') {
      curGroup = {
        animationJob: strAt(t, 0, '[swordman]'),
        variation0: 0,
        variation1: 0,
        layers: [],
        aniScript: '',
      };
      groups.push(curGroup);
    } else if (k === 'variation') {
      if (!curGroup) {
        curGroup = { animationJob: '[swordman]', variation0: 0, variation1: 0, layers: [], aniScript: '' };
        groups.push(curGroup);
      }
      curGroup.variation0 = numAt(t, 0, 0);
      curGroup.variation1 = numAt(t, 1, 0);
    } else if (k === 'layer variation') {
      if (!curGroup) {
        curGroup = { animationJob: '[swordman]', variation0: 0, variation1: 0, layers: [], aniScript: '' };
        groups.push(curGroup);
      }
      curGroup.layers.push({ id: numAt(t, 0, 0), name: strAt(t, 1, '') });
    } else if (k === 'equipment ani script') {
      if (!curGroup) {
        curGroup = { animationJob: '[swordman]', variation0: 0, variation1: 0, layers: [], aniScript: '' };
        groups.push(curGroup);
      }
      curGroup.aniScript = strAt(t, 0, '');
    } else if (k === 'custom animation') {
      titleCustomAnim.value = strAt(t, 0, '');
    }
  }
  weaponAnims.value = groups;

  stats.eqPhyAtkMin = numAt(findTag('equipment physical attack'), 0);
  stats.eqPhyAtkMax = numAt(findTag('equipment physical attack'), 1);
  stats.eqMagAtkMin = numAt(findTag('equipment magical attack'), 0);
  stats.eqMagAtkMax = numAt(findTag('equipment magical attack'), 1);
  stats.sepAtkMin = numAt(findTag('separate attack'), 0);
  stats.sepAtkMax = numAt(findTag('separate attack'), 1);
  stats.eqPhyDefMin = numAt(findTag('equipment physical defense'), 0);
  stats.eqPhyDefMax = numAt(findTag('equipment physical defense'), 1);
  stats.eqMagDefMin = numAt(findTag('equipment magical defense'), 0);
  stats.eqMagDefMax = numAt(findTag('equipment magical defense'), 1);

  stats.str = numAt(findTag('physical attack'));
  stats.intel = numAt(findTag('magical attack'));
  stats.vit = numAt(findTag('physical defense'));
  stats.spr = numAt(findTag('magical defense'));
  stats.hpMax = numAt(findTag('HP MAX'));
  stats.mpMax = numAt(findTag('MP MAX'));
  stats.hpRegen = numAt(findTag('HP regen speed'));
  stats.mpRegen = numAt(findTag('MP regen speed'));
  stats.attackSpeed = numAt(findTag('attack speed'));
  stats.castSpeed = numAt(findTag('cast speed'));
  stats.moveSpeed = numAt(findTag('move speed'));
  stats.roomMoveSpeedRate = numAt(findTag('room list move speed rate'));
  stats.phyCrit = numAt(findTag('physical critical hit'));
  stats.magCrit = numAt(findTag('magical critical hit'));
  stats.stuck = numAt(findTag('stuck'));
  stats.stuckRes = numAt(findTag('stuck resistance'));
  stats.hitRecovery = numAt(findTag('hit recovery'));
  stats.jumpPower = numAt(findTag('jump power'));
  stats.inventoryLimit = numAt(findTag('inventory limit'));
  stats.antiEvil = numAt(findTag('anti evil'));

  stats.fireElem = numAt(findTag('fire element')) > 0;
  stats.waterElem = numAt(findTag('water element')) > 0;
  stats.lightElem = numAt(findTag('light element')) > 0;
  stats.darkElem = numAt(findTag('dark element')) > 0;
  stats.fireAtk = numAt(findTag('fire attack'));
  stats.waterAtk = numAt(findTag('water attack'));
  stats.lightAtk = numAt(findTag('light attack'));
  stats.darkAtk = numAt(findTag('dark attack'));
  stats.allElemAtk = numAt(findTag('all elemental attack'));
  stats.fireRes = numAt(findTag('fire resistance'));
  stats.waterRes = numAt(findTag('water resistance'));
  stats.lightRes = numAt(findTag('light resistance'));
  stats.darkRes = numAt(findTag('dark resistance'));
  stats.allElemRes = numAt(findTag('all elemental resistance'));

  stats.allStatusRes = numAt(findTag('all activestatus resistance'));
  stats.blindRes = numAt(findTag('blind resistance'));
  stats.lightningRes = numAt(findTag('lightning resistance'));
  stats.burnRes = numAt(findTag('burn resistance'));
  stats.freezeRes = numAt(findTag('freeze resistance'));
  stats.holdRes = numAt(findTag('hold resistance'));
  stats.sleepRes = numAt(findTag('sleep resistance'));
  stats.bleedingRes = numAt(findTag('bleeding resistance'));
  stats.confuseRes = numAt(findTag('confuse resistance'));
  stats.curseRes = numAt(findTag('curse resistance'));
  stats.stoneRes = numAt(findTag('stone resistance'));

  const normalizeRecMode = (v: string) => (v === '+' || v === '[static]' ? '+' : '%');
  const normalizeRecTarget = (v: string) => (v === 'party' || v === '[party]' ? 'party' : 'myself');

  const hpRec = findTag('hp recovery');
  if (hpRec) {
    const first = String(hpRec.values[0]?.value ?? '');
    if (first === '%' || first === '+' || first === '[percent]' || first === '[static]') {
      stackEffect.hpRecoveryMode = normalizeRecMode(first);
      stackEffect.hpRecoveryVal = numAt(hpRec, 1);
      stackEffect.hpRecoveryDur = numAt(hpRec, 2);
      stackEffect.hpRecoveryTarget = normalizeRecTarget(strAt(hpRec, 3, 'myself'));
    } else {
      stackEffect.hpRecoveryVal = numAt(hpRec, 0);
      stackEffect.hpRecoveryDur = numAt(hpRec, 1);
      stackEffect.hpRecoveryMode = normalizeRecMode(strAt(hpRec, 2, '%'));
      stackEffect.hpRecoveryTarget = normalizeRecTarget(strAt(hpRec, 3, 'myself'));
    }
  }
  const mpRec = findTag('mp recovery');
  if (mpRec) {
    const first = String(mpRec.values[0]?.value ?? '');
    if (first === '%' || first === '+' || first === '[percent]' || first === '[static]') {
      stackEffect.mpRecoveryMode = normalizeRecMode(first);
      stackEffect.mpRecoveryVal = numAt(mpRec, 1);
      stackEffect.mpRecoveryDur = numAt(mpRec, 2);
      stackEffect.mpRecoveryTarget = normalizeRecTarget(strAt(mpRec, 3, 'myself'));
    } else {
      stackEffect.mpRecoveryVal = numAt(mpRec, 0);
      stackEffect.mpRecoveryDur = numAt(mpRec, 1);
      stackEffect.mpRecoveryMode = normalizeRecMode(strAt(mpRec, 2, '%'));
      stackEffect.mpRecoveryTarget = normalizeRecTarget(strAt(mpRec, 3, 'myself'));
    }
  }
  const cureTag = findTag('active status recovery');
  if (cureTag && cureTag.values.length > 0) {
    stackEffect.activeStatusRecovery = strAt(cureTag, 0);
    stackEffect.activeStatusLevel = cureTag.values.length > 1 ? numAt(cureTag, 1, 999) : 999;
    stackEffect.activeStatusTarget = normalizeRecTarget(strAt(cureTag, 2, 'myself'));
  }

  const scTag = findTag('stat change');
  if (scTag && scTag.values.length >= 2) {
    const vals = scTag.values;
    let i = 0;
    while (i < vals.length) {
      const v0 = vals[i]?.value;
      if ((v0 === '+' || v0 === '-' || v0 === '%') && i + 2 < vals.length) {
        const num = Number(vals[i + 1]?.value || 0);
        const statName = String(vals[i + 2]?.value ?? '');
        stackEffect.statChanges.push({
          stat: statName,
          unit: v0 === '%' ? '%' : '+',
          val: v0 === '-' ? -Math.abs(num) : num,
        });
        i += 3;
      } else {
        const statName = String(v0 ?? '');
        const next = vals[i + 1]?.value;
        if (next === '+' || next === '-' || next === '%') {
          const num = Number(vals[i + 2]?.value || 0);
          const hasPct = vals[i + 3]?.value === '%';
          stackEffect.statChanges.push({
            stat: statName,
            unit: next === '%' || hasPct ? '%' : '+',
            val: next === '-' ? -Math.abs(num) : num,
          });
          i += hasPct ? 4 : 3;
        } else {
          stackEffect.statChanges.push({ stat: statName, unit: '+', val: Number(next || 0) });
          i += 2;
        }
      }
    }
  }
  stackEffect.statChangeDuration = numAt(findTag('stat change duration'));
  stackEffect.effectMaintenance = numAt(findTag('effect maintenance'));
  stackEffect.expBonusRate = numAt(findTag('exp bonus rate'));
  stackEffect.pcExpBonusRate = numAt(findTag('pc exp bonus rate'));
  stackEffect.consumeItem = !!findTag('consume item');
  stackEffect.expirationDate = numAt(findTag('expiration date'));
  stackEffect.usablePeriod = numAt(findTag('usable period'));

  const nmTag = findTag('need material');
  if (nmTag && nmTag.values.length >= 2) {
    for (let i = 0; i + 1 < nmTag.values.length; i += 2) {
      stackEffect.needMaterials.push({
        itemId: Number(nmTag.values[i]?.value || 0),
        count: Number(nmTag.values[i + 1]?.value || 0),
      });
    }
  }

  // 解析 [skill levelup]
  for (const t of rawTags.value) {
    if (t.tag.toLowerCase() === 'skill levelup') {
      const vals = t.values;
      for (let i = 0; i + 2 < vals.length; i += 3) {
        skillLevelUps.value.push({
          job: String(vals[i]?.value || '[swordman]'),
          skillId: Number(vals[i + 1]?.value || 0),
          delta: Number(vals[i + 2]?.value || 1),
        });
      }
    } else if (t.tag.toLowerCase() === 'skill data up') {
      const vals = t.values;
      for (let i = 0; i + 6 < vals.length; i += 7) {
        skillDataUps.value.push({
          job: String(vals[i]?.value || '[swordman]'),
          skillId: Number(vals[i + 1]?.value || 0),
          scope: String(vals[i + 2]?.value || '[dungeon type]'),
          targetKind: String(vals[i + 3]?.value || '[level]'),
          dataIndex: Number(vals[i + 4]?.value || 0),
          unit: String(vals[i + 5]?.value || '%'),
          pct: Number(vals[i + 6]?.value || 0),
        });
      }
    }
  }

  // 解析简单 [if] ... [/if] [then] ... [/then] 触发块
  const tags = rawTags.value;
  for (let i = 0; i < tags.length; i++) {
    if (tags[i]?.tag.toLowerCase() !== 'if') continue;
    const ifBody: PvfTagDto[] = [];
    let j = i + 1;
    while (j < tags.length && tags[j]?.tag.toLowerCase() !== '/if') {
      if (tags[j]) ifBody.push(tags[j]!);
      j++;
    }
    if (j >= tags.length || tags[j + 1]?.tag.toLowerCase() !== 'then') continue;
    const thenBody: PvfTagDto[] = [];
    let k = j + 2;
    while (k < tags.length && tags[k]?.tag.toLowerCase() !== '/then') {
      if (tags[k]) thenBody.push(tags[k]!);
      k++;
    }
    const whenTag = ifBody.find((x) => ['attack success', 'hit', 'casting', 'time'].includes(x.tag.toLowerCase()));
    if (!whenTag) {
      i = k;
      continue;
    }
    const coolTag = ifBody.find((x) => x.tag.toLowerCase() === 'cooltime');
    const probTag = thenBody.find((x) => x.tag.toLowerCase() === 'probability');
    const durTag = thenBody.find((x) => x.tag.toLowerCase() === 'duration');
    const tgtTag = thenBody.find((x) => x.tag.toLowerCase() === 'target');
    const actions: TriggerActionRule[] = [];
    for (const a of thenBody) {
      const ak = a.tag.toLowerCase();
      if (ak === 'stat') {
        const num = Number(a.values[2]?.value || 0);
        actions.push({
          kind: 'stat',
          statKey: String(a.values[0]?.value || 'physical attack'),
          val: a.values[1]?.value === '-' ? -Math.abs(num) : num,
          statusName: 'bleeding', statusLevel: 50, statusProb: 5, restoreType: 'hp', resetJob: '[swordman]', resetSkillId: 1,
        });
      } else if (ak === 'add absolute damage') {
        actions.push({
          kind: 'add absolute damage', statKey: 'physical attack', val: Number(a.values[2]?.value || 5),
          statusName: 'bleeding', statusLevel: 50, statusProb: 5, restoreType: 'hp', resetJob: '[swordman]', resetSkillId: 1,
        });
      } else if (ak === 'increase damage' || ak === 'increase critical damage') {
        actions.push({
          kind: ak as any, statKey: 'physical attack', val: Number(a.values[1]?.value || 10),
          statusName: 'bleeding', statusLevel: 50, statusProb: 5, restoreType: 'hp', resetJob: '[swordman]', resetSkillId: 1,
        });
      } else if (ak === 'active status') {
        actions.push({
          kind: 'active status', statKey: 'physical attack', val: 0,
          statusName: String(a.values[0]?.value || 'bleeding'),
          statusLevel: Number(a.values[1]?.value || 50),
          statusProb: Number(a.values[2]?.value || 5),
          restoreType: 'hp', resetJob: '[swordman]', resetSkillId: 1,
        });
      } else if (ak === 'restore') {
        actions.push({
          kind: 'restore', statKey: 'physical attack', val: Number(a.values[2]?.value || 5),
          statusName: 'bleeding', statusLevel: 50, statusProb: 5,
          restoreType: String(a.values[0]?.value || 'hp') === 'mp' ? 'mp' : 'hp',
          resetJob: '[swordman]', resetSkillId: 1,
        });
      } else if (ak === 'skill cooltime reset') {
        actions.push({
          kind: 'skill cooltime reset', statKey: 'physical attack', val: 0,
          statusName: 'bleeding', statusLevel: 50, statusProb: 5, restoreType: 'hp',
          resetJob: String(a.values[0]?.value || '[swordman]'),
          resetSkillId: Number(a.values[1]?.value || 1),
        });
      }
    }
    if (actions.length > 0) {
      triggerRules.value.push({
        when: whenTag.tag.toLowerCase() as any,
        timeIntervalMs: whenTag.tag.toLowerCase() === 'time' ? Number(whenTag.values[0]?.value || 60000) : 60000,
        cooltimeMs: Number(coolTag?.values[0]?.value || 0),
        probability: Number(probTag?.values[0]?.value || 100),
        durationMs: Number(durTag?.values[0]?.value || 10000),
        target: String(tgtTag?.values[0]?.value || 'myself') === 'enemy' ? 'enemy' : 'myself',
        actions,
      });
    }
    i = k;
  }
};

const syncFormToTags = () => {
  const managedSingleTags = new Set([
    'name', 'name2', 'rarity', 'grade', 'minimum level', 'maximum level',
    'attach type', 'usable job', '/usable job', 'equipment type', 'stackable type',
    'sub type', 'item group name', 'weight', 'durability', 'stack limit',
    'price', 'repair price', 'value', 'cool time', 'cooltime group',
    'possible kiri protect', 'basic explain', 'detail explain', 'explain',
    'flavor text', 'move wav', 'use wav', 'icon', 'icon mark', 'field image',
    'animation job', 'variation', 'layer variation', 'equipment ani script', 'custom animation', '/custom animation',
    'equipment physical attack', 'equipment magical attack', 'separate attack',
    'equipment physical defense', 'equipment magical defense',
    'physical attack', 'magical attack', 'physical defense', 'magical defense',
    'hp max', 'mp max', 'hp regen speed', 'mp regen speed',
    'attack speed', 'cast speed', 'move speed', 'room list move speed rate',
    'physical critical hit', 'magical critical hit', 'stuck', 'stuck resistance',
    'hit recovery', 'jump power', 'inventory limit', 'anti evil',
    'fire element', 'water element', 'light element', 'dark element',
    'fire attack', 'water attack', 'light attack', 'dark attack', 'all elemental attack',
    'fire resistance', 'water resistance', 'light resistance', 'dark resistance', 'all elemental resistance',
    'all activestatus resistance', 'blind resistance', 'lightning resistance',
    'burn resistance', 'freeze resistance', 'hold resistance', 'sleep resistance',
    'bleeding resistance', 'confuse resistance', 'curse resistance', 'stone resistance',
    'hp recovery', 'mp recovery', 'active status recovery', 'stat change', '/stat change',
    'stat change duration', 'effect maintenance', 'exp bonus rate', 'pc exp bonus rate',
    'consume item', 'expiration date', 'usable period', 'need material',
    'skill levelup', '/skill levelup', 'skill data up', '/skill data up',
  ]);

  // 过滤掉可解析的 [if]/[then] 块（不可解析的复杂块保留在 preserved 中）
  const unparsedPreserved: PvfTagDto[] = [];
  for (let i = 0; i < rawTags.value.length; i++) {
    const t = rawTags.value[i];
    if (!t) continue;
    const tl = t.tag.toLowerCase();
    if (tl === 'if') {
      let j = i + 1;
      const ifBody: PvfTagDto[] = [];
      while (j < rawTags.value.length && rawTags.value[j]?.tag.toLowerCase() !== '/if') {
        if (rawTags.value[j]) ifBody.push(rawTags.value[j]!);
        j++;
      }
      if (j < rawTags.value.length && rawTags.value[j + 1]?.tag.toLowerCase() === 'then') {
        let k = j + 2;
        while (k < rawTags.value.length && rawTags.value[k]?.tag.toLowerCase() !== '/then') k++;
        const hasKnownWhen = ifBody.some((x) => ['attack success', 'hit', 'casting', 'time'].includes(x.tag.toLowerCase()));
        if (hasKnownWhen) {
          i = k;
          continue;
        }
      }
    }
    if (!managedSingleTags.has(tl)) unparsedPreserved.push(t);
  }
  const preserved = unparsedPreserved;
  const out: PvfTagDto[] = [];
  const pushStr = (tag: string, v: string) => {
    if (v !== undefined && v !== null && v !== '') {
      out.push({ tag, values: [{ type: 7, value: v }] });
    }
  };
  const pushInt = (tag: string, v: number, allowZero = false) => {
    if (allowZero || (v !== 0 && Number.isFinite(v))) {
      out.push({ tag, values: [{ type: 2, value: Math.trunc(v) }] });
    }
  };
  const pushPairInt = (tag: string, a: number, b: number) => {
    if (a !== 0 || b !== 0) {
      out.push({ tag, values: [{ type: 2, value: Math.trunc(a) }, { type: 2, value: Math.trunc(b) }] });
    }
  };

  pushStr('name', basic.name.trim());
  pushStr('name2', basic.name2.trim());
  pushInt('grade', basic.grade, true);
  pushInt('rarity', basic.rarity, true);
  if (basic.usableJobs.length > 0) {
    out.push({
      tag: 'usable job',
      values: basic.usableJobs.map((j) => ({ type: 7, value: j })),
    });
    out.push({ tag: '/usable job', values: [] });
  }
  pushStr('attach type', basic.attachType);
  pushInt('minimum level', basic.minimumLevel, true);
  pushInt('maximum level', basic.maximumLevel, false);

  if (icons.iconPath.trim()) {
    out.push({
      tag: 'icon',
      values: [{ type: 7, value: icons.iconPath.trim() }, { type: 2, value: Math.trunc(icons.iconIndex || 0) }],
    });
  }
  if (icons.iconMarkPath.trim()) {
    out.push({
      tag: 'icon mark',
      values: [{ type: 7, value: icons.iconMarkPath.trim() }, { type: 2, value: Math.trunc(icons.iconMarkIndex || 0) }],
    });
  }
  if (icons.fieldImagePath.trim()) {
    out.push({
      tag: 'field image',
      values: [{ type: 7, value: icons.fieldImagePath.trim() }, { type: 2, value: Math.trunc(icons.fieldImageIndex || 0) }],
    });
  }

  if (formKind.value === 'equipment') {
    out.push({
      tag: 'equipment type',
      values: [{ type: 7, value: basic.subCategory }, { type: 2, value: Math.trunc(basic.subCategorySlot || 0) }],
    });
    pushInt('sub type', basic.subType, false);
    pushStr('item group name', (basic.itemGroupName || '').trim());
    if (!isTitle.value && !isAvatar.value) {
      pushInt('durability', basic.durability, false);
      pushInt('repair price', basic.repairPrice, false);
      if (basic.possibleKiriProtect) pushInt('possible kiri protect', 1, true);
    }
  } else {
    out.push({
      tag: 'stackable type',
      values: [{ type: 7, value: basic.subCategory }, { type: 2, value: Math.trunc(basic.subCategorySlot || 0) }],
    });
    pushInt('stack limit', basic.stackLimit, true);
    pushStr('item group name', (basic.itemGroupName || '').trim());
  }

  pushInt('weight', basic.weight, false);
  pushInt('price', basic.price, false);
  pushInt('value', basic.value, false);
  pushInt('cool time', basic.coolTime, false);
  pushInt('cooltime group', basic.cooltimeGroup, false);
  pushStr('move wav', basic.moveWav.trim());
  pushStr('use wav', basic.useWav.trim());
  const encodeExplain = (s: string) => s.replace(/\r?\n/g, '\\n').replace(/%/g, '%%');
  pushStr('basic explain', encodeExplain(basic.basicExplain));
  pushStr('detail explain', encodeExplain(basic.detailExplain));
  pushStr('explain', encodeExplain(basic.explain));
  pushStr('flavor text', encodeExplain(basic.flavorText));

  if (formKind.value === 'equipment') {
    for (const g of weaponAnims.value) {
      if (g.animationJob) out.push({ tag: 'animation job', values: [{ type: 7, value: g.animationJob }] });
      out.push({
        tag: 'variation',
        values: [{ type: 2, value: Math.trunc(g.variation0 || 0) }, { type: 2, value: Math.trunc(g.variation1 || 0) }],
      });
      for (const l of g.layers) {
        if (l.name.trim()) {
          out.push({
            tag: 'layer variation',
            values: [{ type: 2, value: Math.trunc(l.id || 0) }, { type: 7, value: l.name.trim() }],
          });
        }
      }
      if (g.aniScript.trim()) {
        out.push({ tag: 'equipment ani script', values: [{ type: 7, value: g.aniScript.trim() }] });
      }
    }
    if (titleCustomAnim.value.trim()) {
      out.push({ tag: 'custom animation', values: [{ type: 7, value: titleCustomAnim.value.trim() }] });
      out.push({ tag: '/custom animation', values: [] });
    }

    pushPairInt('equipment physical attack', stats.eqPhyAtkMin, stats.eqPhyAtkMax);
    pushPairInt('equipment magical attack', stats.eqMagAtkMin, stats.eqMagAtkMax);
    pushPairInt('separate attack', stats.sepAtkMin, stats.sepAtkMax);
    pushPairInt('equipment physical defense', stats.eqPhyDefMin, stats.eqPhyDefMax);
    pushPairInt('equipment magical defense', stats.eqMagDefMin, stats.eqMagDefMax);
    pushInt('physical attack', stats.str);
    pushInt('magical attack', stats.intel);
    pushInt('physical defense', stats.vit);
    pushInt('magical defense', stats.spr);
    pushInt('HP MAX', stats.hpMax);
    pushInt('MP MAX', stats.mpMax);
    pushInt('HP regen speed', stats.hpRegen);
    pushInt('MP regen speed', stats.mpRegen);
    pushInt('attack speed', stats.attackSpeed);
    pushInt('cast speed', stats.castSpeed);
    pushInt('move speed', stats.moveSpeed);
    if (stats.roomMoveSpeedRate !== 0) {
      out.push({ tag: 'room list move speed rate', values: [{ type: 4, value: Number(stats.roomMoveSpeedRate) }] });
    }
    pushInt('physical critical hit', stats.phyCrit);
    pushInt('magical critical hit', stats.magCrit);
    pushInt('stuck', stats.stuck);
    pushInt('stuck resistance', stats.stuckRes);
    pushInt('hit recovery', stats.hitRecovery);
    pushInt('jump power', stats.jumpPower);
    pushInt('inventory limit', stats.inventoryLimit);
    pushInt('anti evil', stats.antiEvil);

    if (stats.fireElem) pushInt('fire element', 1, true);
    if (stats.waterElem) pushInt('water element', 1, true);
    if (stats.lightElem) pushInt('light element', 1, true);
    if (stats.darkElem) pushInt('dark element', 1, true);
    pushInt('fire attack', stats.fireAtk);
    pushInt('water attack', stats.waterAtk);
    pushInt('light attack', stats.lightAtk);
    pushInt('dark attack', stats.darkAtk);
    pushInt('all elemental attack', stats.allElemAtk);
    pushInt('fire resistance', stats.fireRes);
    pushInt('water resistance', stats.waterRes);
    pushInt('light resistance', stats.lightRes);
    pushInt('dark resistance', stats.darkRes);
    pushInt('all elemental resistance', stats.allElemRes);

    pushInt('all activestatus resistance', stats.allStatusRes);
    pushInt('blind resistance', stats.blindRes);
    pushInt('lightning resistance', stats.lightningRes);
    pushInt('burn resistance', stats.burnRes);
    pushInt('freeze resistance', stats.freezeRes);
    pushInt('hold resistance', stats.holdRes);
    pushInt('sleep resistance', stats.sleepRes);
    pushInt('bleeding resistance', stats.bleedingRes);
    pushInt('confuse resistance', stats.confuseRes);
    pushInt('curse resistance', stats.curseRes);
    pushInt('stone resistance', stats.stoneRes);
  } else {
    if (stackEffect.hpRecoveryVal !== 0) {
      out.push({
        tag: 'hp recovery',
        values: [
          { type: 7, value: stackEffect.hpRecoveryMode === '+' || stackEffect.hpRecoveryMode === '[static]' ? '+' : '%' },
          { type: 2, value: Math.trunc(stackEffect.hpRecoveryVal) },
          { type: 2, value: Math.trunc(stackEffect.hpRecoveryDur || 0) },
          { type: 7, value: stackEffect.hpRecoveryTarget === 'party' || stackEffect.hpRecoveryTarget === '[party]' ? 'party' : 'myself' },
        ],
      });
    }
    if (stackEffect.mpRecoveryVal !== 0) {
      out.push({
        tag: 'mp recovery',
        values: [
          { type: 7, value: stackEffect.mpRecoveryMode === '+' || stackEffect.mpRecoveryMode === '[static]' ? '+' : '%' },
          { type: 2, value: Math.trunc(stackEffect.mpRecoveryVal) },
          { type: 2, value: Math.trunc(stackEffect.mpRecoveryDur || 0) },
          { type: 7, value: stackEffect.mpRecoveryTarget === 'party' || stackEffect.mpRecoveryTarget === '[party]' ? 'party' : 'myself' },
        ],
      });
    }
    if (stackEffect.activeStatusRecovery.trim()) {
      out.push({
        tag: 'active status recovery',
        values: [
          { type: 7, value: stackEffect.activeStatusRecovery.trim() },
          { type: 2, value: Math.trunc(stackEffect.activeStatusLevel || 999) },
          { type: 7, value: stackEffect.activeStatusTarget === 'party' ? 'party' : 'myself' },
        ],
      });
    }
    if (stackEffect.statChanges.length > 0) {
      const vals: PvfValueDto[] = [];
      for (const sc of stackEffect.statChanges) {
        if (sc.stat.trim()) {
          if (sc.unit === '%') {
            vals.push({ type: 7, value: '%' });
            vals.push({ type: 2, value: Math.trunc(sc.val || 0) });
            vals.push({ type: 7, value: sc.stat.trim() });
          } else {
            vals.push({ type: 7, value: sc.val < 0 ? '-' : '+' });
            vals.push({ type: 2, value: Math.abs(Math.trunc(sc.val || 0)) });
            vals.push({ type: 7, value: sc.stat.trim() });
          }
        }
      }
      if (vals.length > 0) {
        out.push({ tag: 'stat change', values: vals });
        out.push({ tag: '/stat change', values: [] });
      }
    }
    pushInt('stat change duration', stackEffect.statChangeDuration);
    pushInt('effect maintenance', stackEffect.effectMaintenance);
    pushInt('exp bonus rate', stackEffect.expBonusRate);
    pushInt('pc exp bonus rate', stackEffect.pcExpBonusRate);
    if (stackEffect.consumeItem) out.push({ tag: 'consume item', values: [] });
    pushInt('expiration date', stackEffect.expirationDate);
    pushInt('usable period', stackEffect.usablePeriod);
    if (stackEffect.needMaterials.length > 0) {
      const vals: PvfValueDto[] = [];
      for (const nm of stackEffect.needMaterials) {
        if (nm.itemId > 0) {
          vals.push({ type: 2, value: Math.trunc(nm.itemId) });
          vals.push({ type: 2, value: Math.trunc(nm.count || 1) });
        }
      }
      if (vals.length > 0) out.push({ tag: 'need material', values: vals });
    }
  }

  if (formKind.value === 'equipment') {
    if (skillLevelUps.value.length > 0) {
      const vals: PvfValueDto[] = [];
      for (const s of skillLevelUps.value) {
        if (s.job && s.skillId > 0) {
          vals.push({ type: 7, value: s.job });
          vals.push({ type: 2, value: Math.trunc(s.skillId) });
          vals.push({ type: 2, value: Math.trunc(s.delta || 1) });
        }
      }
      if (vals.length > 0) {
        out.push({ tag: 'skill levelup', values: vals });
        out.push({ tag: '/skill levelup', values: [] });
      }
    }
    if (skillDataUps.value.length > 0) {
      const vals: PvfValueDto[] = [];
      for (const s of skillDataUps.value) {
        if (s.job && s.skillId > 0) {
          const isSlotKind = s.targetKind === '[level]' || s.targetKind === '[static]';
          vals.push({ type: 7, value: s.job });
          vals.push({ type: 2, value: Math.trunc(s.skillId) });
          vals.push({ type: 7, value: s.scope || '[dungeon type]' });
          vals.push({ type: 7, value: s.targetKind || '[level]' });
          vals.push({ type: 2, value: isSlotKind ? Math.trunc(s.dataIndex || 0) : 0 });
          vals.push({ type: 7, value: s.unit || '%' });
          vals.push({ type: 2, value: Math.trunc(s.pct || 0) });
        }
      }
      if (vals.length > 0) {
        out.push({ tag: 'skill data up', values: vals });
        out.push({ tag: '/skill data up', values: [] });
      }
    }
    for (const r of triggerRules.value) {
      out.push({ tag: 'if', values: [] });
      if (r.when === 'time') {
        out.push({ tag: 'time', values: [{ type: 2, value: Math.trunc(r.timeIntervalMs || 60000) }, { type: 2, value: 1 }, { type: 2, value: 1000 }] });
      } else {
        out.push({ tag: r.when, values: [{ type: 2, value: 1 }] });
      }
      if (r.cooltimeMs > 0) {
        out.push({ tag: 'cooltime', values: [{ type: 2, value: Math.trunc(r.cooltimeMs) }] });
      }
      out.push({ tag: '/if', values: [] });
      out.push({ tag: 'then', values: [] });
      out.push({ tag: 'target', values: [{ type: 7, value: r.target }, { type: 2, value: -1 }] });
      if (r.durationMs > 0) {
        out.push({ tag: 'duration', values: [{ type: 2, value: Math.trunc(r.durationMs) }] });
      }
      if (r.probability > 0 && r.probability < 100) {
        out.push({ tag: 'probability', values: [{ type: 2, value: Math.trunc(r.probability) }] });
      }
      for (const a of r.actions) {
        if (a.kind === 'stat') {
          out.push({
            tag: 'stat',
            values: [
              { type: 7, value: a.statKey },
              { type: 7, value: a.val < 0 ? '-' : '+' },
              { type: 2, value: Math.abs(Math.trunc(a.val || 0)) },
            ],
          });
        } else if (a.kind === 'add absolute damage') {
          out.push({
            tag: 'add absolute damage',
            values: [{ type: 7, value: 'all' }, { type: 7, value: '%' }, { type: 2, value: Math.trunc(a.val || 5) }],
          });
        } else if (a.kind === 'increase damage' || a.kind === 'increase critical damage') {
          out.push({
            tag: a.kind,
            values: [{ type: 7, value: '%' }, { type: 2, value: Math.trunc(a.val || 10) }],
          });
        } else if (a.kind === 'active status') {
          out.push({
            tag: 'active status',
            values: [
              { type: 7, value: a.statusName },
              { type: 2, value: Math.trunc(a.statusLevel || 50) },
              { type: 2, value: Math.trunc(a.statusProb || 5) },
            ],
          });
        } else if (a.kind === 'restore') {
          out.push({
            tag: 'restore',
            values: [
              { type: 7, value: a.restoreType },
              { type: 7, value: '%' },
              { type: 2, value: Math.trunc(a.val || 5) },
              { type: 2, value: 0 },
            ],
          });
        } else if (a.kind === 'skill cooltime reset') {
          out.push({
            tag: 'skill cooltime reset',
            values: [{ type: 7, value: a.resetJob }, { type: 2, value: Math.trunc(a.resetSkillId || 1) }],
          });
        }
      }
      out.push({ tag: '/then', values: [] });
    }
  }

  rawTags.value = [...out, ...preserved];
};

const loadModalData = async () => {
  formKind.value = props.kind;
  activeTab.value = 'basic';
  selectedNewTag.value = '';
  loading.value = true;
  try {
    const animRes = await Request.get<any>('/api/v1/pvf/animations');
    animPresets.layScripts = animRes.data?.layScripts || [];
    animPresets.titleAnis = animRes.data?.titleAnis || [];
    animPresets.animationJobs = animRes.data?.animationJobs || [];
    if (Object.keys(skillsByJob.value).length === 0) {
      try {
        const skRes = await Request.get<Record<string, { id: number; name: string }[]>>('/api/v1/pvf/skills');
        skillsByJob.value = skRes.data || {};
      } catch {}
    }

    if ((props.mode === 'edit' || props.mode === 'copy') && props.itemId) {
      const detailRes = await Request.get<any>(`/api/v1/pvf/item/${props.kind}/${props.itemId}`);
      const detail = detailRes.data;
      rawTags.value = (detail.tags || []).map((t: any) => ({
        tag: t.tag,
        values: (t.values || []).map((v: any) => ({ type: v.type, value: v.value })),
      }));
      hydrateFromTags();

      if (props.mode === 'copy') {
        const nextRes = await Request.get<{ id: number }>('/api/v1/pvf/item/next-id', { params: { kind: props.kind } });
        const newId = Number(nextRes.data?.id || 100001);
        itemId.value = newId;
        scriptPath.value = `${props.kind}/custom/${props.kind === 'equipment' ? 'equ' : 'stk'}_${newId}.${props.kind === 'equipment' ? 'equ' : 'stk'}`;
        if (basic.name) basic.name = `${basic.name} (复制)`;
      } else {
        itemId.value = detail.id;
        scriptPath.value = detail.path || '';
      }
    } else {
      const nextRes = await Request.get<{ id: number }>('/api/v1/pvf/item/next-id', { params: { kind: props.kind } });
      itemId.value = Number(nextRes.data?.id || 100001);
      scriptPath.value = `${props.kind}/custom/${props.kind === 'equipment' ? 'equ' : 'stk'}_${itemId.value}.${props.kind === 'equipment' ? 'equ' : 'stk'}`;
      rawTags.value = [];
      resetFormState();
    }
  } catch (e: any) {
    Message.error(e?.message || '加载 PVF 物品脚本失败');
  } finally {
    loading.value = false;
  }
};

watch(
  () => props.visible,
  (v) => {
    if (v) {
      loadModalData();
    }
  }
);

const onChangeKind = async (rawKind: any) => {
  const newKind: 'equipment' | 'stackable' = rawKind === 'stackable' ? 'stackable' : 'equipment';
  formKind.value = newKind;
  if (props.mode === 'create' || props.mode === 'copy') {
    try {
      const nextRes = await Request.get<{ id: number }>('/api/v1/pvf/item/next-id', { params: { kind: newKind } });
      itemId.value = Number(nextRes.data?.id || 100001);
    } catch {}
    scriptPath.value = `${newKind}/custom/${newKind === 'equipment' ? 'equ' : 'stk'}_${itemId.value}.${newKind === 'equipment' ? 'equ' : 'stk'}`;
    if (props.mode === 'create') resetFormState();
  }
};

const onArmorSubTypeChange = (val: any) => {
  const num = Number(val || 0);
  basic.subType = num;
  const spec = ARMOR_SUB_TYPE_OPTIONS.find((a) => a.value === num);
  if (spec && isArmor.value) {
    const part = basic.subCategory.slice(1, -1);
    basic.itemGroupName = `${spec.prefix} ${part}`;
  }
};

const addTriggerRule = () => {
  triggerRules.value.push({
    when: 'attack success',
    timeIntervalMs: 60000,
    cooltimeMs: 30000,
    probability: 5,
    durationMs: 20000,
    target: 'myself',
    actions: [
      {
        kind: 'stat',
        statKey: 'physical attack',
        val: 50,
        statusName: 'bleeding',
        statusLevel: 50,
        statusProb: 5,
        restoreType: 'hp',
        resetJob: '[swordman]',
        resetSkillId: 1,
      },
    ],
  });
};

const onSubCategoryChange = (rawVal: any) => {
  const val = String(rawVal || '');
  const list = formKind.value === 'equipment' ? EQUIPMENT_TYPE_OPTIONS : STACKABLE_TYPE_OPTIONS;
  const found = list.find((o) => o.value === val);
  if (found) basic.subCategorySlot = found.slot;
};

const openIconPicker = (target: 'icon' | 'iconMark' | 'fieldImage') => {
  iconPickerTarget.value = target;
  if (target === 'icon') {
    iconPickerInitPath.value = icons.iconPath;
    iconPickerInitIndex.value = icons.iconIndex;
  } else if (target === 'iconMark') {
    iconPickerInitPath.value = icons.iconMarkPath;
    iconPickerInitIndex.value = icons.iconMarkIndex;
  } else {
    iconPickerInitPath.value = icons.fieldImagePath;
    iconPickerInitIndex.value = icons.fieldImageIndex;
  }
  iconPickerVisible.value = true;
};

const onIconSelected = (payload: { path: string; index: number }) => {
  if (iconPickerTarget.value === 'icon') {
    icons.iconPath = payload.path;
    icons.iconIndex = payload.index;
  } else if (iconPickerTarget.value === 'iconMark') {
    icons.iconMarkPath = payload.path;
    icons.iconMarkIndex = payload.index;
  } else {
    icons.fieldImagePath = payload.path;
    icons.fieldImageIndex = payload.index;
  }
};

const addWeaponAnimGroup = () => {
  weaponAnims.value.push({
    animationJob: '[swordman]',
    variation0: 0,
    variation1: 0,
    layers: [{ id: 650, name: 'katana_c' }],
    aniScript: animPresets.layScripts[0] || 'equipment/character/swordman.lay',
  });
};

const addSelectedTag = () => {
  const tagName = selectedNewTag.value.trim();
  if (!tagName) {
    Message.warning('请先从下拉列表选择或输入一个词条');
    return;
  }
  const meta = findTagMeta(tagName);
  const values: PvfValueDto[] = meta
    ? meta.params.map((p) => ({ type: p.type, value: p.defaultVal }))
    : [{ type: 7, value: '' }];
  rawTags.value.push({ tag: meta ? meta.tag : tagName, values });
  if (meta?.hasCloser) {
    rawTags.value.push({ tag: `/${meta.tag}`, values: [] });
  }
  selectedNewTag.value = '';
};

const onRawTagChanged = (t: PvfTagDto) => {
  const meta = findTagMeta(t.tag);
  if (meta && t.values.length === 0 && meta.params.length > 0) {
    t.values = meta.params.map((p) => ({ type: p.type, value: p.defaultVal }));
  }
};

const handleSave = () => {
  if (!basic.name.trim()) {
    Message.warning('请填写物品名称');
    return;
  }
  if (activeTab.value !== 'raw') {
    syncFormToTags();
  }
  Modal.confirm({
    title: '保存并应用到服务端 PVF',
    content: '保存后会重打包 Script.pvf、更新服务端文件，并在后台异步重启与校验运行中的游戏频道。确定继续？',
    onOk: async () => {
      saving.value = true;
      const msgId = 'pvf-save-sse';
      Message.loading({ id: msgId, content: '正在连接服务端保存 PVF...', duration: 0 });
      try {
        const res = await runPvfSse<any>(
          '/api/v1/pvf/item/save/stream',
          {
            method: 'POST',
            body: {
              kind: formKind.value,
              id: itemId.value,
              path: scriptPath.value.trim(),
              tags: rawTags.value,
            },
          },
          (p) => {
            Message.loading({ id: msgId, content: `[${p.percent}%] ${p.message}`, duration: 0 });
          }
        );
        Message.success({
          id: msgId,
          content: res?.message || 'PVF 已保存并应用，频道正在后台异步重启',
          duration: 4000,
        });
        emit('saved', res);
        emit('update:visible', false);
      } catch (e: any) {
        Message.error({ id: msgId, content: e?.message || '保存 PVF 失败', duration: 4000 });
      } finally {
        saving.value = false;
      }
    },
  });
};
</script>

<template>
  <a-modal
    :visible="visible"
    :title="modalTitle"
    :width="'min(1120px, 95vw)'"
    :body-style="{ overflow: 'hidden', padding: '12px 20px' }"
    :mask-closable="false"
    @cancel="emit('update:visible', false)"
  >
    <a-spin :loading="loading" style="width: 100%">
      <a-tabs v-model:active-key="activeTab" type="line" class="pvf-editor-tabs" @change="(k) => { if (k === 'raw') syncFormToTags(); }">
        <!-- 1. 基础信息 -->
        <a-tab-pane key="basic" title="基础信息">
          <a-form :model="basic" layout="vertical" size="small" class="pvf-form">
            <div class="editor-card">
              <div class="editor-card-title">身份与分类</div>
              <div class="grid-4">
                <a-form-item label="PVF 物品大类">
                  <a-select :model-value="formKind" :disabled="mode === 'edit'" @change="onChangeKind">
                    <a-option value="equipment">装备 / 武器 / 称号</a-option>
                    <a-option value="stackable">消耗品 / 材料 / 礼盒</a-option>
                  </a-select>
                </a-form-item>
                <a-form-item label="物品 ID">
                  <a-input-number v-model="itemId" :min="1" :disabled="mode === 'edit'" />
                </a-form-item>
                <a-form-item label="脚本路径 (PVF 内路径)" class="span-2">
                  <a-input v-model="scriptPath" placeholder="如 equipment/custom/equ_100001.equ" />
                </a-form-item>

                <a-form-item label="物品名称 [name]" required class="span-2">
                  <a-input v-model="basic.name" placeholder="输入物品名称" />
                </a-form-item>
                <a-form-item label="英文 / 副名称 [name2]" class="span-2">
                  <a-input v-model="basic.name2" placeholder="可选" />
                </a-form-item>

                <a-form-item label="稀有度 [rarity]">
                  <a-select v-model="basic.rarity" :options="RARITY_OPTIONS" />
                </a-form-item>
                <a-form-item label="品级 [grade]">
                  <a-input-number v-model="basic.grade" :min="0" />
                </a-form-item>
                <a-form-item :label="formKind === 'equipment' ? '装备部位 [equipment type]' : '道具分类 [stackable type]'">
                  <a-select
                    v-model="basic.subCategory"
                    :options="formKind === 'equipment' ? EQUIPMENT_TYPE_OPTIONS : STACKABLE_TYPE_OPTIONS"
                    allow-search
                    @change="onSubCategoryChange"
                  />
                </a-form-item>
                <a-form-item label="部位槽位号">
                  <a-input-number v-model="basic.subCategorySlot" :min="0" />
                </a-form-item>

                <a-form-item :label="isWeapon ? '武器类型 (联动子类型与组名)' : isArmor ? '防具材质 [sub type]' : '子类型 [sub type]'" class="span-2">
                  <a-select
                    v-if="isWeapon"
                    v-model="selectedWeaponKey"
                    :options="WEAPON_TYPE_OPTIONS.map((w) => ({ label: w.label, value: w.key }))"
                    allow-search
                    placeholder="选择武器类型（太刀/巨剑/光剑等）"
                  />
                  <a-select
                    v-else-if="isArmor"
                    :model-value="basic.subType"
                    :options="ARMOR_SUB_TYPE_OPTIONS"
                    @change="onArmorSubTypeChange"
                  />
                  <a-input-number v-else v-model="basic.subType" :min="0" />
                </a-form-item>
                <a-form-item label="物品组名 [item group name]" class="span-2">
                  <a-select
                    v-model="basic.itemGroupName"
                    :options="itemGroupOptions"
                    allow-clear
                    allow-search
                    allow-create
                    placeholder="选择或输入组名"
                  />
                </a-form-item>
              </div>
            </div>

            <div class="editor-card">
              <div class="editor-card-title">穿戴限制与交易参数</div>
              <div class="grid-4">
                <a-form-item label="绑定 / 交易类型">
                  <a-select v-model="basic.attachType" :options="ATTACH_TYPE_OPTIONS" />
                </a-form-item>
                <a-form-item label="最低使用等级">
                  <a-input-number v-model="basic.minimumLevel" :min="0" />
                </a-form-item>
                <a-form-item label="最高使用等级">
                  <a-input-number v-model="basic.maximumLevel" :min="0" />
                </a-form-item>
                <a-form-item label="重量 (克)">
                  <a-input-number v-model="basic.weight" :min="0" />
                </a-form-item>

                <a-form-item label="商店价 [price]">
                  <a-input-number v-model="basic.price" :min="0" />
                </a-form-item>
                <a-form-item label="出售价 [value]">
                  <a-input-number v-model="basic.value" :min="0" />
                </a-form-item>
                <a-form-item v-if="formKind === 'equipment' && !isTitle && !isAvatar" label="修理费 [repair price]">
                  <a-input-number v-model="basic.repairPrice" :min="0" />
                </a-form-item>
                <a-form-item v-else-if="formKind === 'stackable'" label="堆叠上限 [stack limit]">
                  <a-input-number v-model="basic.stackLimit" :min="1" />
                </a-form-item>
                <a-form-item label="冷却时间 (ms)">
                  <a-input-number v-model="basic.coolTime" :min="0" />
                </a-form-item>

                <a-form-item v-if="formKind === 'equipment' && !isTitle && !isAvatar" label="耐久度 [durability]">
                  <a-input-number v-model="basic.durability" :min="0" />
                </a-form-item>
                <a-form-item v-if="formKind === 'equipment' && !isTitle && !isAvatar" label="凯丽强化保护">
                  <a-switch v-model="basic.possibleKiriProtect" />
                </a-form-item>
                <a-form-item v-if="formKind === 'stackable'" label="冷却组 [cooltime group]">
                  <a-input-number v-model="basic.cooltimeGroup" :min="0" />
                </a-form-item>
              </div>
              <a-form-item label="可用职业 [usable job]" style="margin-top: 6px; margin-bottom: 0">
                <a-checkbox-group v-model="basic.usableJobs" :options="USABLE_JOB_OPTIONS" class="job-check-grid" />
              </a-form-item>
            </div>

            <div class="editor-card">
              <div class="editor-card-title">音效与文本描述</div>
              <div class="grid-2">
                <a-form-item label="移动 / 拾取音效 [move wav]">
                  <a-auto-complete v-model="basic.moveWav" :data="MOVE_WAV_OPTIONS" placeholder="选择或输入音效名" allow-clear />
                </a-form-item>
                <a-form-item label="使用音效 [use wav]">
                  <a-auto-complete v-model="basic.useWav" :data="USE_WAV_OPTIONS" placeholder="选择或输入音效名" allow-clear />
                </a-form-item>
                <a-form-item :label="formKind === 'equipment' ? '基础说明 [basic explain]' : '道具说明 [explain]'">
                  <a-textarea v-if="formKind === 'equipment'" v-model="basic.basicExplain" :auto-size="{ minRows: 4, maxRows: 6 }" />
                  <a-textarea v-else v-model="basic.explain" :auto-size="{ minRows: 4, maxRows: 6 }" />
                </a-form-item>
                <a-form-item :label="formKind === 'equipment' ? '详细说明 [detail explain]' : '背景故事 [flavor text]'">
                  <a-textarea v-if="formKind === 'equipment'" v-model="basic.detailExplain" :max-length="240" show-word-limit placeholder="服务端对详细说明有长度限制，建议不超过 240 字" :auto-size="{ minRows: 4, maxRows: 6 }" />
                  <a-textarea v-else v-model="basic.flavorText" :auto-size="{ minRows: 4, maxRows: 6 }" />
                </a-form-item>
              </div>
            </div>
          </a-form>
        </a-tab-pane>

        <!-- 2. 图标与外观 -->
        <a-tab-pane key="icon" title="图标与外观">
          <div class="grid-3">
            <div class="editor-card icon-card-box">
              <div class="editor-card-title">主图标 [icon]</div>
              <div class="icon-preview-center">
                <div class="icon-frame">
                  <ItemImg :icon="{ path: icons.iconPath, index: icons.iconIndex }" :rarity="basic.rarity" style="width: 52px; height: 52px" />
                </div>
              </div>
              <a-form :model="icons" layout="vertical" size="small">
                <a-form-item label="NPK 路径 (.img)">
                  <a-input v-model="icons.iconPath" placeholder="Item/weapon/swordman/katana.img" />
                </a-form-item>
                <a-form-item label="帧索引">
                  <a-input-number v-model="icons.iconIndex" :min="0" />
                </a-form-item>
              </a-form>
              <a-button type="primary" long size="small" @click="openIconPicker('icon')">从 ImagePacks2 浏览选择</a-button>
            </div>

            <div class="editor-card icon-card-box">
              <div class="editor-card-title">图标角标 [icon mark]</div>
              <div class="icon-preview-center">
                <div class="icon-frame">
                  <ItemImg :icon="{ path: icons.iconMarkPath, index: icons.iconMarkIndex }" :rarity="0" style="width: 52px; height: 52px" />
                </div>
              </div>
              <a-form :model="icons" layout="vertical" size="small">
                <a-form-item label="NPK 路径 (.img)">
                  <a-input v-model="icons.iconMarkPath" placeholder="Item/IconMark.img" />
                </a-form-item>
                <a-form-item label="帧索引">
                  <a-input-number v-model="icons.iconMarkIndex" :min="0" />
                </a-form-item>
              </a-form>
              <a-button long size="small" @click="openIconPicker('iconMark')">从 ImagePacks2 浏览选择</a-button>
            </div>

            <div class="editor-card icon-card-box">
              <div class="editor-card-title">地面掉落图 [field image]</div>
              <div class="icon-preview-center">
                <div class="icon-frame">
                  <ItemImg :icon="{ path: icons.fieldImagePath, index: icons.fieldImageIndex }" :rarity="0" style="width: 52px; height: 52px" />
                </div>
              </div>
              <a-form :model="icons" layout="vertical" size="small">
                <a-form-item label="NPK 路径 (.img)">
                  <a-input v-model="icons.fieldImagePath" placeholder="Item/field_equip.img" />
                </a-form-item>
                <a-form-item label="帧索引">
                  <a-input-number v-model="icons.fieldImageIndex" :min="0" />
                </a-form-item>
              </a-form>
              <a-button long size="small" @click="openIconPicker('fieldImage')">从 ImagePacks2 浏览选择</a-button>
            </div>
          </div>
        </a-tab-pane>

        <!-- 3. 武器 / 称号 / 时装动画 -->
        <a-tab-pane v-if="formKind === 'equipment'" key="animation" :title="isTitle ? '称号动画' : isAvatar ? '时装外观动画' : '武器动画'">
          <div v-if="isTitle" class="editor-card">
            <div class="editor-card-title">称号动态特效 [custom animation]</div>
            <a-form :model="{ titleCustomAnim }" layout="vertical" size="small">
              <a-form-item label="动画文件路径 (.ani)">
                <a-auto-complete
                  v-model="titleCustomAnim"
                  :data="animPresets.titleAnis"
                  placeholder="输入或选择 TitleAnimation/...ani"
                  allow-clear
                />
              </a-form-item>
            </a-form>
          </div>

          <div class="editor-card">
            <div class="section-bar">
              <span class="editor-card-title" style="margin-bottom: 0">
                {{ isWeapon ? '武器外观动画组' : isAvatar ? '时装图层动画组' : '装备外观动画组' }}
              </span>
              <a-button type="primary" size="small" @click="addWeaponAnimGroup">+ 添加动画组</a-button>
            </div>

            <a-empty v-if="weaponAnims.length === 0" description="暂无外观动画组（点击右上角可添加）" />

            <div v-for="(g, gi) in weaponAnims" :key="gi" class="sub-card">
              <div class="sub-card-head">
                <strong>动画组 #{{ gi + 1 }}</strong>
                <a-button size="mini" status="danger" @click="weaponAnims.splice(gi, 1)">删除组</a-button>
              </div>
              <a-form :model="g" layout="vertical" size="small">
                <div class="grid-3">
                  <a-form-item label="适用职业 [animation job]">
                    <a-select v-model="g.animationJob" :options="USABLE_JOB_OPTIONS" allow-create />
                  </a-form-item>
                  <a-form-item label="变体编号 Variation [0, 1]">
                    <div class="pair-inputs">
                      <a-input-number v-model="g.variation0" style="min-width: 64px" />
                      <span>/</span>
                      <a-input-number v-model="g.variation1" style="min-width: 64px" />
                    </div>
                  </a-form-item>
                  <a-form-item label="动作脚本 [equipment ani script]">
                    <a-auto-complete v-model="g.aniScript" :data="animPresets.layScripts" placeholder="equipment/character/swordman.lay" />
                  </a-form-item>
                </div>
              </a-form>

              <div class="layer-box">
                <div class="layer-head">
                  <span>图层列表 [layer variation]</span>
                  <a-button size="mini" type="outline" @click="g.layers.push({ id: 0, name: '' })">+ 添加图层</a-button>
                </div>
                <div v-for="(l, li) in g.layers" :key="li" class="layer-row">
                  <a-input-number v-model="l.id" placeholder="图层ID (如 650)" style="width: 160px" />
                  <a-input v-model="l.name" placeholder="图层部件名 (如 bswdc / katana_c)" style="flex: 1" />
                  <a-button size="mini" status="danger" @click="g.layers.splice(li, 1)">删除</a-button>
                </div>
              </div>
            </div>
          </div>
        </a-tab-pane>

        <!-- 4. 装备属性 -->
        <a-tab-pane v-if="formKind === 'equipment'" key="stats" title="装备属性">
          <a-form :model="stats" layout="vertical" size="small" class="pvf-form">
            <div class="editor-card">
              <div class="editor-card-title">基础攻防与四维</div>
              <div class="grid-4">
                <a-form-item label="物理攻击 (主值 ~ 副值)"><div class="pair-inputs"><a-input-number v-model="stats.eqPhyAtkMin" /><span>~</span><a-input-number v-model="stats.eqPhyAtkMax" /></div></a-form-item>
                <a-form-item label="魔法攻击 (主值 ~ 副值)"><div class="pair-inputs"><a-input-number v-model="stats.eqMagAtkMin" /><span>~</span><a-input-number v-model="stats.eqMagAtkMax" /></div></a-form-item>
                <a-form-item label="独立攻击 (主值 ~ 副值)"><div class="pair-inputs"><a-input-number v-model="stats.sepAtkMin" /><span>~</span><a-input-number v-model="stats.sepAtkMax" /></div></a-form-item>
                <a-form-item label="物理防御 (主值 ~ 副值)"><div class="pair-inputs"><a-input-number v-model="stats.eqPhyDefMin" /><span>~</span><a-input-number v-model="stats.eqPhyDefMax" /></div></a-form-item>
                <a-form-item label="魔法防御 (主值 ~ 副值)"><div class="pair-inputs"><a-input-number v-model="stats.eqMagDefMin" /><span>~</span><a-input-number v-model="stats.eqMagDefMax" /></div></a-form-item>
                <a-form-item label="力量 [physical attack]"><a-input-number v-model="stats.str" /></a-form-item>
                <a-form-item label="智力 [magical attack]"><a-input-number v-model="stats.intel" /></a-form-item>
                <a-form-item label="体力 [physical defense]"><a-input-number v-model="stats.vit" /></a-form-item>
                <a-form-item label="精神 [magical defense]"><a-input-number v-model="stats.spr" /></a-form-item>
                <a-form-item label="抗魔值 [anti evil]"><a-input-number v-model="stats.antiEvil" /></a-form-item>
              </div>
            </div>

            <div class="editor-card">
              <div class="editor-card-title">生命 / 速度 / 暴击 / 杂项</div>
              <div class="grid-4">
                <a-form-item label="HP 上限"><a-input-number v-model="stats.hpMax" /></a-form-item>
                <a-form-item label="MP 上限"><a-input-number v-model="stats.mpMax" /></a-form-item>
                <a-form-item label="HP 回复"><a-input-number v-model="stats.hpRegen" /></a-form-item>
                <a-form-item label="MP 回复"><a-input-number v-model="stats.mpRegen" /></a-form-item>
                <a-form-item label="攻击速度 (千分比)"><a-input-number v-model="stats.attackSpeed" /></a-form-item>
                <a-form-item label="施放速度 (千分比)"><a-input-number v-model="stats.castSpeed" /></a-form-item>
                <a-form-item label="移动速度 (千分比)"><a-input-number v-model="stats.moveSpeed" /></a-form-item>
                <a-form-item label="城镇移速倍率"><a-input-number v-model="stats.roomMoveSpeedRate" :step="0.1" /></a-form-item>
                <a-form-item label="物理暴击 (%)"><a-input-number v-model="stats.phyCrit" /></a-form-item>
                <a-form-item label="魔法暴击 (%)"><a-input-number v-model="stats.magCrit" /></a-form-item>
                <a-form-item label="命中率"><a-input-number v-model="stats.stuck" /></a-form-item>
                <a-form-item label="回避率"><a-input-number v-model="stats.stuckRes" /></a-form-item>
                <a-form-item label="硬直"><a-input-number v-model="stats.hitRecovery" /></a-form-item>
                <a-form-item label="跳跃力"><a-input-number v-model="stats.jumpPower" /></a-form-item>
                <a-form-item label="负重上限"><a-input-number v-model="stats.inventoryLimit" /></a-form-item>
              </div>
            </div>

            <div class="editor-card">
              <div class="editor-card-title">属性攻击、属强与异常抗性</div>
              <div class="grid-4" style="margin-bottom: 8px">
                <a-form-item label="火属性攻击"><a-switch v-model="stats.fireElem" /></a-form-item>
                <a-form-item label="冰属性攻击"><a-switch v-model="stats.waterElem" /></a-form-item>
                <a-form-item label="光属性攻击"><a-switch v-model="stats.lightElem" /></a-form-item>
                <a-form-item label="暗属性攻击"><a-switch v-model="stats.darkElem" /></a-form-item>
              </div>
              <div class="grid-4">
                <a-form-item label="火属性强化"><a-input-number v-model="stats.fireAtk" /></a-form-item>
                <a-form-item label="冰属性强化"><a-input-number v-model="stats.waterAtk" /></a-form-item>
                <a-form-item label="光属性强化"><a-input-number v-model="stats.lightAtk" /></a-form-item>
                <a-form-item label="暗属性强化"><a-input-number v-model="stats.darkAtk" /></a-form-item>
                <a-form-item label="全属性强化"><a-input-number v-model="stats.allElemAtk" /></a-form-item>
                <a-form-item label="火属性抗性"><a-input-number v-model="stats.fireRes" /></a-form-item>
                <a-form-item label="冰属性抗性"><a-input-number v-model="stats.waterRes" /></a-form-item>
                <a-form-item label="光属性抗性"><a-input-number v-model="stats.lightRes" /></a-form-item>
                <a-form-item label="暗属性抗性"><a-input-number v-model="stats.darkRes" /></a-form-item>
                <a-form-item label="全属性抗性"><a-input-number v-model="stats.allElemRes" /></a-form-item>
                <a-form-item label="全异常抗性"><a-input-number v-model="stats.allStatusRes" /></a-form-item>
                <a-form-item label="失明抗性"><a-input-number v-model="stats.blindRes" /></a-form-item>
                <a-form-item label="感电抗性"><a-input-number v-model="stats.lightningRes" /></a-form-item>
                <a-form-item label="灼伤抗性"><a-input-number v-model="stats.burnRes" /></a-form-item>
                <a-form-item label="冰冻抗性"><a-input-number v-model="stats.freezeRes" /></a-form-item>
                <a-form-item label="出血抗性"><a-input-number v-model="stats.bleedingRes" /></a-form-item>
              </div>
            </div>
          </a-form>
        </a-tab-pane>

        <!-- 4.5 触发特效与技能 -->
        <a-tab-pane v-if="formKind === 'equipment'" key="effects" title="触发特效与技能">
          <div class="editor-card">
            <div class="section-bar">
              <span class="editor-card-title" style="margin-bottom: 0">技能等级增加 [skill levelup]</span>
              <a-button size="small" type="primary" @click="skillLevelUps.push({ job: '[swordman]', skillId: 1, delta: 1 })">+ 添加技能等级</a-button>
            </div>
            <div v-if="skillLevelUps.length === 0" class="empty-hint">暂无技能等级加成</div>
            <div v-for="(s, idx) in skillLevelUps" :key="'sl-' + idx" class="skill-rule-card">
              <div class="skill-grid-3">
                <div class="mini-field">
                  <span class="mini-label">职业</span>
                  <a-select v-model="s.job" :options="USABLE_JOB_OPTIONS.filter((j) => j.value !== '[all]')" size="small" />
                </div>
                <div class="mini-field">
                  <span class="mini-label">技能（支持名称/ID搜索）</span>
                  <a-select v-model="s.skillId" :options="getSkillOptionsForJob(s.job)" allow-search allow-create size="small" placeholder="选择技能" />
                </div>
                <div class="mini-field-inline">
                  <div class="mini-field" style="width: 110px">
                    <span class="mini-label">等级变化</span>
                    <a-input-number v-model="s.delta" size="small" />
                  </div>
                  <a-button size="small" status="danger" style="margin-top: 18px" @click="skillLevelUps.splice(idx, 1)">删除</a-button>
                </div>
              </div>
            </div>
          </div>

          <div class="editor-card">
            <div class="section-bar">
              <span class="editor-card-title" style="margin-bottom: 0">技能效果增强 [skill data up]</span>
              <a-button
                size="small"
                type="primary"
                @click="skillDataUps.push({ job: '[swordman]', skillId: 1, scope: '[dungeon type]', targetKind: '[cooltime]', dataIndex: 0, unit: '%', pct: -10 })"
              >
                + 添加技能增强
              </a-button>
            </div>
            <div v-if="skillDataUps.length === 0" class="empty-hint">暂无技能效果增强</div>
            <div v-for="(s, idx) in skillDataUps" :key="'sd-' + idx" class="skill-rule-card">
              <div class="skill-grid-top">
                <div class="mini-field">
                  <span class="mini-label">职业</span>
                  <a-select v-model="s.job" :options="USABLE_JOB_OPTIONS.filter((j) => j.value !== '[all]')" size="small" />
                </div>
                <div class="mini-field">
                  <span class="mini-label">技能</span>
                  <a-select v-model="s.skillId" :options="getSkillOptionsForJob(s.job)" allow-search allow-create size="small" placeholder="选择技能" />
                </div>
                <div class="mini-field">
                  <span class="mini-label">适用范围</span>
                  <a-select v-model="s.scope" :options="SKILL_DATA_SCOPE_OPTIONS" allow-create size="small" />
                </div>
                <a-button size="small" status="danger" style="align-self: flex-end" @click="skillDataUps.splice(idx, 1)">删除</a-button>
              </div>
              <div class="skill-grid-bottom">
                <div class="mini-field">
                  <span class="mini-label">修改项</span>
                  <a-select v-model="s.targetKind" :options="SKILL_DATA_KIND_OPTIONS" allow-create size="small" />
                </div>
                <div class="mini-field" v-if="s.targetKind === '[level]' || s.targetKind === '[static]'">
                  <span class="mini-label">数据槽位</span>
                  <a-select
                    v-model="s.dataIndex"
                    :options="getSkillDataIndexOptions(s.job, s.skillId, s.targetKind)"
                    allow-create
                    allow-search
                    size="small"
                  />
                </div>
                <div class="mini-field">
                  <span class="mini-label">单位</span>
                  <a-select v-model="s.unit" :options="SKILL_DATA_UNIT_OPTIONS" size="small" />
                </div>
                <div class="mini-field">
                  <span class="mini-label">数值</span>
                  <a-input-number v-model="s.pct" size="small" />
                </div>
              </div>
            </div>
          </div>

          <div class="editor-card">
            <div class="section-bar">
              <span class="editor-card-title" style="margin-bottom: 0">触发类特效 [if] / [then]</span>
              <a-button size="small" type="primary" @click="addTriggerRule">+ 添加触发特效</a-button>
            </div>
            <div v-if="triggerRules.length === 0" class="empty-hint">暂无触发类特效（如攻击时、受击时、定时/每分钟触发）</div>
            <div v-for="(r, ri) in triggerRules" :key="'tr-' + ri" class="sub-card">
              <div class="sub-card-head">
                <strong>触发规则 #{{ ri + 1 }}</strong>
                <a-button size="mini" status="danger" @click="triggerRules.splice(ri, 1)">删除规则</a-button>
              </div>
              <a-form :model="r" layout="vertical" size="small">
                <div class="grid-4">
                  <a-form-item label="触发时机">
                    <a-select v-model="r.when" :options="TRIGGER_WHEN_OPTIONS" />
                  </a-form-item>
                  <a-form-item v-if="r.when === 'time'" label="间隔(ms, 60000=1分)">
                    <a-input-number v-model="r.timeIntervalMs" :min="1000" :step="1000" />
                  </a-form-item>
                  <a-form-item label="内置冷却 (ms)">
                    <a-input-number v-model="r.cooltimeMs" :min="0" :step="1000" />
                  </a-form-item>
                  <a-form-item label="触发几率 (%)">
                    <a-input-number v-model="r.probability" :min="1" :max="100" />
                  </a-form-item>
                  <a-form-item label="持续时间 (ms)">
                    <a-input-number v-model="r.durationMs" :min="0" :step="1000" />
                  </a-form-item>
                  <a-form-item label="作用目标">
                    <a-select v-model="r.target" :options="TRIGGER_TARGET_OPTIONS" />
                  </a-form-item>
                </div>
              </a-form>

              <div class="layer-box">
                <div class="layer-head">
                  <span>触发效果列表</span>
                  <a-button size="mini" type="outline" @click="r.actions.push({ kind: 'stat', statKey: 'physical attack', val: 50, statusName: 'bleeding', statusLevel: 50, statusProb: 5, restoreType: 'hp', resetJob: '[swordman]', resetSkillId: 1 })">+ 添加效果</a-button>
                </div>
                <div v-for="(a, ai) in r.actions" :key="'act-' + ai" class="layer-row">
                  <a-select v-model="a.kind" :options="TRIGGER_EFFECT_OPTIONS" style="width: 240px" size="small" />
                  <template v-if="a.kind === 'stat'">
                    <a-select v-model="a.statKey" :options="STAT_CHANGE_KEY_OPTIONS" allow-search allow-create style="flex: 1" size="small" />
                    <a-input-number v-model="a.val" style="width: 120px" size="small" placeholder="数值" />
                  </template>
                  <template v-else-if="a.kind === 'add absolute damage' || a.kind === 'increase damage' || a.kind === 'increase critical damage'">
                    <a-input-number v-model="a.val" style="width: 150px" size="small" placeholder="百分比%" />
                  </template>
                  <template v-else-if="a.kind === 'active status'">
                    <a-select v-model="a.statusName" :options="ACTIVE_STATUS_OPTIONS" allow-create style="width: 160px" size="small" />
                    <a-input-number v-model="a.statusLevel" style="width: 100px" size="small" placeholder="等级" />
                    <a-input-number v-model="a.statusProb" style="width: 100px" size="small" placeholder="几率%" />
                  </template>
                  <template v-else-if="a.kind === 'restore'">
                    <a-select v-model="a.restoreType" style="width: 110px" size="small"><a-option value="hp">HP</a-option><a-option value="mp">MP</a-option></a-select>
                    <a-input-number v-model="a.val" style="width: 120px" size="small" placeholder="百分比%" />
                  </template>
                  <template v-else-if="a.kind === 'skill cooltime reset'">
                    <a-select v-model="a.resetJob" :options="USABLE_JOB_OPTIONS.filter((j) => j.value !== '[all]')" style="width: 160px" size="small" />
                    <a-select v-model="a.resetSkillId" :options="getSkillOptionsForJob(a.resetJob)" allow-search allow-create style="flex: 1" size="small" />
                  </template>
                  <a-button size="mini" status="danger" @click="r.actions.splice(ai, 1)">删除</a-button>
                </div>
              </div>
            </div>
          </div>
        </a-tab-pane>

        <!-- 5. 消耗品效果 -->
        <a-tab-pane v-if="formKind === 'stackable'" key="stackEffect" title="消耗品效果">
          <a-alert v-if="!isWaste" type="info" style="margin-bottom: 12px">
            当前道具分类为 <strong>{{ basic.subCategory }}</strong>；若需配置礼包内容、附魔卡片或设计图材料，可在“全部一级词条”中选用推荐词条。
          </a-alert>
          <a-form :model="stackEffect" layout="vertical" size="small" class="pvf-form">
            <div class="editor-card">
              <div class="editor-card-title">回复与状态解除</div>
              <div class="grid-4">
                <a-form-item label="HP 回复值"><a-input-number v-model="stackEffect.hpRecoveryVal" /></a-form-item>
                <a-form-item label="HP 回复时长(ms)"><a-input-number v-model="stackEffect.hpRecoveryDur" /></a-form-item>
                <a-form-item label="HP 回复模式"><a-select v-model="stackEffect.hpRecoveryMode"><a-option value="%">百分比 (%)</a-option><a-option value="+">固定值 (+)</a-option></a-select></a-form-item>
                <a-form-item label="HP 回复目标"><a-select v-model="stackEffect.hpRecoveryTarget"><a-option value="myself">自身 (myself)</a-option><a-option value="party">全队 (party)</a-option></a-select></a-form-item>

                <a-form-item label="MP 回复值"><a-input-number v-model="stackEffect.mpRecoveryVal" /></a-form-item>
                <a-form-item label="MP 回复时长(ms)"><a-input-number v-model="stackEffect.mpRecoveryDur" /></a-form-item>
                <a-form-item label="MP 回复模式"><a-select v-model="stackEffect.mpRecoveryMode"><a-option value="%">百分比 (%)</a-option><a-option value="+">固定值 (+)</a-option></a-select></a-form-item>
                <a-form-item label="MP 回复目标"><a-select v-model="stackEffect.mpRecoveryTarget"><a-option value="myself">自身 (myself)</a-option><a-option value="party">全队 (party)</a-option></a-select></a-form-item>

                <a-form-item label="解除异常状态"><a-select v-model="stackEffect.activeStatusRecovery" :options="ACTIVE_STATUS_OPTIONS" allow-clear allow-create /></a-form-item>
                <a-form-item label="异常解除等级"><a-input-number v-model="stackEffect.activeStatusLevel" :min="-1" /></a-form-item>
                <a-form-item label="异常解除目标"><a-select v-model="stackEffect.activeStatusTarget"><a-option value="myself">自身 (myself)</a-option><a-option value="party">全队 (party)</a-option></a-select></a-form-item>
                <a-form-item label="使用后消耗"><a-switch v-model="stackEffect.consumeItem" /></a-form-item>

                <a-form-item label="经验倍率加成"><a-input-number v-model="stackEffect.expBonusRate" /></a-form-item>
                <a-form-item label="网吧经验加成"><a-input-number v-model="stackEffect.pcExpBonusRate" /></a-form-item>
                <a-form-item label="Buff 持续时长(ms)"><a-input-number v-model="stackEffect.statChangeDuration" /></a-form-item>
                <a-form-item label="效果保持规则"><a-input-number v-model="stackEffect.effectMaintenance" :min="0" /></a-form-item>
              </div>
            </div>

            <div class="editor-card">
              <div class="section-bar">
                <span class="editor-card-title" style="margin-bottom: 0">属性增益 [stat change]</span>
                <a-button size="small" type="primary" @click="stackEffect.statChanges.push({ stat: 'physical attack', unit: '+', val: 50 })">+ 添加属性</a-button>
              </div>
              <div v-if="stackEffect.statChanges.length === 0" class="empty-hint">暂无属性增益规则</div>
              <div v-for="(sc, idx) in stackEffect.statChanges" :key="idx" class="layer-row">
                <a-select v-model="sc.stat" :options="STAT_CHANGE_KEY_OPTIONS" allow-create allow-search style="flex: 1" />
                <a-select v-model="sc.unit" style="width: 120px">
                  <a-option value="+">固定值 (+)</a-option>
                  <a-option value="%">百分比 (%)</a-option>
                </a-select>
                <a-input-number v-model="sc.val" style="width: 130px" />
                <a-button size="small" status="danger" @click="stackEffect.statChanges.splice(idx, 1)">删除</a-button>
              </div>
            </div>
          </a-form>
        </a-tab-pane>

        <!-- 6. 全部一级词条 -->
        <a-tab-pane key="raw" title="全部一级词条">
          <div class="editor-card" style="padding: 10px 12px">
            <div class="tag-picker-bar" style="margin-bottom: 0">
              <a-select
                v-model="selectedNewTag"
                placeholder="选择要添加的 PVF 词条（已按当前物品类型优先推荐，支持中文搜索）"
                allow-search
                allow-create
                style="flex: 1"
              >
                <a-optgroup :label="`当前类型推荐 (${basic.subCategory})`">
                  <a-option v-for="m in scopedTagGroups.recommended" :key="'rec-' + m.tag" :value="m.tag">
                    [{{ GROUP_LABELS[m.group] }}] {{ m.zhName }} [{{ m.tag }}] — {{ m.desc }}
                  </a-option>
                </a-optgroup>
                <a-optgroup label="其他 PVF 词条">
                  <a-option v-for="m in scopedTagGroups.others" :key="'oth-' + m.tag" :value="m.tag">
                    [{{ GROUP_LABELS[m.group] }}] {{ m.zhName }} [{{ m.tag }}] — {{ m.desc }}
                  </a-option>
                </a-optgroup>
              </a-select>
              <a-button type="primary" @click="addSelectedTag">+ 添加选中词条</a-button>
            </div>
          </div>

          <div class="raw-tag-list">
            <div v-for="(t, ti) in rawTags" :key="ti" class="raw-tag-row">
              <div class="raw-tag-left">
                <a-select
                  v-model="t.tag"
                  size="small"
                  allow-search
                  allow-create
                  style="width: 100%"
                  @change="onRawTagChanged(t)"
                >
                  <a-option v-for="m in scopedTagGroups.recommended" :key="'r-' + m.tag" :value="m.tag">
                    {{ m.zhName }} [{{ m.tag }}]
                  </a-option>
                  <a-option v-for="m in scopedTagGroups.others" :key="'o-' + m.tag" :value="m.tag">
                    {{ m.zhName }} [{{ m.tag }}]
                  </a-option>
                </a-select>
                <div class="raw-tag-zh" v-if="findTagMeta(t.tag)">
                  <span class="zh-title">{{ findTagMeta(t.tag)?.zhName }}</span>
                  <span class="zh-desc">{{ findTagMeta(t.tag)?.desc }}</span>
                </div>
                <div class="raw-tag-zh" v-else-if="t.tag.startsWith('/')">
                  <span class="zh-desc">块级结束标签</span>
                </div>
              </div>

              <div class="raw-tag-vals">
                <div v-for="(v, vi) in t.values" :key="vi" class="raw-val-chip">
                  <span class="param-label" v-if="findTagMeta(t.tag)?.params?.[vi]">
                    {{ findTagMeta(t.tag)?.params?.[vi]?.label }}:
                  </span>
                  <a-select
                    v-if="findTagMeta(t.tag)?.params?.[vi]?.options || (t.tag === 'usable job' && findTagMeta(t.tag)?.params?.[0]?.options)"
                    v-model="v.value"
                    :options="findTagMeta(t.tag)?.params?.[vi]?.options || findTagMeta(t.tag)?.params?.[0]?.options"
                    allow-create
                    allow-search
                    size="mini"
                    style="width: 185px"
                  />
                  <template v-else>
                    <a-select v-model="v.type" style="width: 68px" size="mini">
                      <a-option :value="2">int</a-option>
                      <a-option :value="4">float</a-option>
                      <a-option :value="7">str</a-option>
                    </a-select>
                    <a-input-number v-if="v.type === 2 || v.type === 1 || v.type === 3" v-model="v.value" size="mini" style="width: 100px" />
                    <a-input-number v-else-if="v.type === 4" v-model="v.value" :step="0.1" size="mini" style="width: 100px" />
                    <a-input v-else v-model="v.value" size="mini" style="width: 170px" />
                  </template>
                  <a-button size="mini" status="danger" @click="t.values.splice(vi, 1)">×</a-button>
                </div>
                <a-button v-if="!t.tag.startsWith('/')" size="mini" @click="t.values.push({ type: 7, value: '' })">+ 值</a-button>
              </div>
              <a-button size="mini" status="danger" @click="rawTags.splice(ti, 1)">删除</a-button>
            </div>
          </div>
        </a-tab-pane>
      </a-tabs>
    </a-spin>

    <template #footer>
      <a-button @click="emit('update:visible', false)">取消</a-button>
      <a-button type="primary" :loading="saving" @click="handleSave">保存并应用到服务端 PVF</a-button>
    </template>

    <NpkIconPickerModal
      v-model:visible="iconPickerVisible"
      :initial-path="iconPickerInitPath"
      :initial-index="iconPickerInitIndex"
      @select="onIconSelected"
    />
  </a-modal>
</template>

<style scoped>
.pvf-editor-tabs :deep(.arco-tabs-content) {
  max-height: calc(74vh - 52px);
  overflow-y: auto;
  overflow-x: hidden;
  padding-top: 12px;
  padding-right: 4px;
}
.pvf-form :deep(.arco-form-item) {
  margin-bottom: 8px;
}
.editor-card {
  background: var(--color-fill-1);
  border: 1px solid var(--color-border-2);
  border-radius: 8px;
  padding: 12px 14px;
  margin-bottom: 12px;
}
.editor-card-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--color-text-1);
  margin-bottom: 10px;
}
.grid-4 {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px 12px;
}
.grid-3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 12px;
}
.span-2 {
  grid-column: span 2;
}
.job-check-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
}
.icon-card-box {
  display: flex;
  flex-direction: column;
  margin-bottom: 0;
}
.icon-preview-center {
  display: flex;
  justify-content: center;
  margin-bottom: 10px;
}
.icon-frame {
  width: 64px;
  height: 64px;
  border-radius: 8px;
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  display: flex;
  align-items: center;
  justify-content: center;
}
.section-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.tag-picker-bar {
  display: flex;
  gap: 8px;
}
.sub-card {
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 10px;
}
.sub-card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.layer-box {
  margin-top: 6px;
  padding-top: 8px;
  border-top: 1px dashed var(--color-border-2);
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.layer-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: var(--color-text-2);
}
.layer-row {
  display: flex;
  gap: 8px;
  align-items: center;
}
.empty-hint {
  padding: 12px 0 4px;
  font-size: 12px;
  color: var(--color-text-3);
}
.pair-inputs {
  display: flex;
  align-items: center;
  gap: 6px;
}
.pair-inputs > span {
  color: var(--color-text-3);
}
.skill-rule-card {
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  border-radius: 6px;
  padding: 10px 12px;
  margin-bottom: 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.skill-grid-3 {
  display: grid;
  grid-template-columns: 190px minmax(200px, 1fr) auto;
  gap: 10px;
  align-items: end;
}
.skill-grid-top {
  display: grid;
  grid-template-columns: 180px minmax(200px, 1fr) 165px auto;
  gap: 10px;
  align-items: end;
}
.skill-grid-bottom {
  display: grid;
  grid-template-columns: 195px minmax(200px, 1fr) 125px 135px;
  gap: 10px;
  align-items: end;
}
.mini-field {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.mini-field-inline {
  display: flex;
  gap: 8px;
  align-items: flex-end;
}
.mini-label {
  font-size: 11px;
  color: var(--color-text-3);
}
.raw-tag-list {
  max-height: 460px;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.raw-tag-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 10px 12px;
  background: var(--color-fill-1);
  border: 1px solid var(--color-border-2);
  border-radius: 6px;
}
.raw-tag-left {
  width: 240px;
  flex: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.raw-tag-zh {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 11px;
  line-height: 1.35;
}
.zh-title {
  font-weight: 600;
  color: rgb(var(--primary-6));
}
.zh-desc {
  color: var(--color-text-3);
}
.raw-tag-vals {
  flex: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}
.raw-val-chip {
  display: flex;
  gap: 4px;
  align-items: center;
  background: var(--color-bg-2);
  padding: 3px 6px;
  border-radius: 4px;
  border: 1px solid var(--color-border-1);
}
.param-label {
  font-size: 11px;
  color: var(--color-text-2);
}
</style>
