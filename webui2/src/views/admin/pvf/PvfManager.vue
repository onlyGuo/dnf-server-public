<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, nextTick } from 'vue';
import Request from '../../../api/Request';
import { Message, Modal } from '@arco-design/web-vue';
import ItemImg from '../../../components/ItemImg.vue';
import ItemTooltip from '../../../components/ItemTooltip.vue';
import PvfItemEditorModal from './PvfItemEditorModal.vue';
import { runPvfSse } from './pvfSse';
import { refreshImagePackIcons } from '../../../components/imagePackRevision';
import { getJobText, rarityColor, rarityGradient, type PvfItem } from '../../../components/itemDetails';

type PageResult<T> = {
  totalSize: number;
  page: number;
  pageSize: number;
  list: T[];
};

type PvfInfo = {
  size: string;
  equipmentCount: number;
  itemCount: number;
  canUpload: boolean;
  available: boolean;
  gameAvailable: boolean;
  error?: string;
};

type PvfUploadResult = {
  restarted: string[];
  failed: { process: string; message: string }[];
  runningCount: number;
};

type ImagePackStatus = {
  available: boolean;
  packCount: number;
  imageCount: number;
  revision: string;
  uploaded: boolean;
  canUpload: boolean;
  maxUploadBytes: number;
  warning?: string;
};

const imagePackStatus = ref<ImagePackStatus | null>(null);

const pvfInfo = ref<PvfInfo>({
  size: '加载中',
  equipmentCount: 0,
  itemCount: 0,
  canUpload: false,
  available: false,
  gameAvailable: false
});
const pvfInfoLoaded = ref(false);

const loading = ref(false);
const list = ref<PvfItem[]>([]);
const total = ref(0);
const page = ref(1);
const pageSize = ref(30);

const keyword = ref('');

type Category = { key: string; label: string; type: 'equipment' | 'stackable' | ''; subType: string };

const categoryGroups = ref([
  {
    key: 'equipment',
    label: '装备',
    children: [
      { key: 'equipment_all', label: '全部', type: 'equipment', subType: '' },
      { key: 'weapon', label: '武器', type: 'equipment', subType: 'weapon' },
      { key: 'titleName', label: '称号', type: 'equipment', subType: 'titleName' },
      { key: 'coat', label: '上衣', type: 'equipment', subType: 'coat' },
      { key: 'shoulder', label: '护肩', type: 'equipment', subType: 'shoulder' },
      { key: 'pants', label: '裤子', type: 'equipment', subType: 'pants' },
      { key: 'shoes', label: '鞋子', type: 'equipment', subType: 'shoes' },
      { key: 'waist', label: '腰带', type: 'equipment', subType: 'waist' },
      { key: 'amulet', label: '项链', type: 'equipment', subType: 'amulet' },
      { key: 'wrist', label: '手镯', type: 'equipment', subType: 'wrist' },
      { key: 'ring', label: '戒指', type: 'equipment', subType: 'ring' },
      { key: 'support', label: '辅助装备', type: 'equipment', subType: 'support' },
      { key: 'magicStone', label: '魔法石', type: 'equipment', subType: 'magicStone' },
      { key: 'creature', label: '宠物', type: 'equipment', subType: 'creature' }
    ] as Category[]
  },
  {
    key: 'stackable',
    label: '道具',
    children: [
      { key: 'stackable_all', label: '全部', type: 'stackable', subType: '' },
      { key: 'waste', label: '消耗品', type: 'stackable', subType: 'waste' },
      { key: 'material', label: '材料', type: 'stackable', subType: 'material' },
      { key: 'recipe', label: '设计图', type: 'stackable', subType: 'recipe' },
      { key: 'material_expert_job', label: '副职业', type: 'stackable', subType: 'material_expert_job' },
      { key: 'quest', label: '任务道具', type: 'stackable', subType: 'quest' },
      { key: 'booster', label: '礼盒', type: 'stackable', subType: 'booster' },
      { key: 'feed', label: '饲料', type: 'stackable', subType: 'feed' },
      { key: 'creature', label: '宠物', type: 'stackable', subType: 'creature' },
      { key: 'etc', label: '杂物', type: 'stackable', subType: 'etc' },
      { key: 'throwItem', label: '投掷物', type: 'stackable', subType: 'throwItem' },
      { key: 'legacy', label: '罐子', type: 'stackable', subType: 'legacy' }
    ] as Category[]
  }
]);

const allCategory: Category = { key: 'all', label: '全部分类', type: '', subType: '' };
const selectedCategoryKey = ref(allCategory.key);
const selectedCategory = computed<Category>(() => {
  if (selectedCategoryKey.value === allCategory.key) return allCategory;
  for (const group of categoryGroups.value) {
    const found = group.children.find((c: Category) => c.key === selectedCategoryKey.value);
    if (found) return found;
  }
  return allCategory;
});

const groupOpen = ref<Record<string, boolean>>({ equipment: true, stackable: true });

const getTypeText = (it: PvfItem) => {
  return it.equipmentTypeStr || it.stackableTypeStr || it.equipmentType || it.stackableType || it.type || '';
};

const buildSearchUrl = () => {
  const params: string[] = [];
  const kw = keyword.value.trim();
  const cat = selectedCategory.value;
  if (kw) params.push(`keyword=${encodeURIComponent(kw)}`);
  if (cat.type) params.push(`type=${encodeURIComponent(cat.type)}`);
  if (cat.subType) params.push(`subType=${encodeURIComponent(cat.subType)}`);
  params.push(`page=${page.value}`);
  params.push(`pageSize=${pageSize.value}`);
  return `/api/v1/pvf/search${params.length ? `?${params.join('&')}` : ''}`;
};

const loadPvfInfo = async () => {
  const res = await Request.get('/api/v1/pvf/info', { timeout: 0 });
  pvfInfo.value = {
    size: res.data?.size ?? '未配置',
    equipmentCount: res.data?.equipmentCount ?? 0,
    itemCount: res.data?.itemCount ?? 0,
    canUpload: !!res.data?.canUpload,
    available: !!res.data?.available,
    gameAvailable: !!res.data?.gameAvailable,
    error: res.data?.error
  };
  pvfInfoLoaded.value = true;
};

const loadImagePackStatus = async () => {
  const res = await Request.get<ImagePackStatus>('/api/v1/pvf/imagepacks/status');
  imagePackStatus.value = res.data;
};

const loadList = async () => {
  if (!pvfInfo.value.available) {
    list.value = [];
    total.value = 0;
    return;
  }
  loading.value = true;
  try {
    const res = await Request.get<PageResult<PvfItem>>(buildSearchUrl());
    list.value = res.data?.list ?? [];
    total.value = res.data?.totalSize ?? 0;
  } catch (e: any) {
    Message.error(e?.message || '加载失败');
  } finally {
    loading.value = false;
  }
};

// ========== PVF 在线编辑 & 下载 ==========
const editorVisible = ref(false);
const editorMode = ref<'create' | 'edit' | 'copy'>('create');
const editorKind = ref<'equipment' | 'stackable'>('equipment');
const editorItemId = ref<number | undefined>(undefined);
const downloadingPvf = ref(false);
const downloadingImagePacks = ref(false);

const resolveItemKind = (it: PvfItem): 'equipment' | 'stackable' => {
  const t = (it.type || '').toLowerCase();
  if (t.includes('equipment') || t.includes('装备')) return 'equipment';
  return 'stackable';
};

const openCreateItem = () => {
  editorMode.value = 'create';
  editorKind.value = selectedCategoryKey.value.startsWith('stackable:') ? 'stackable' : 'equipment';
  editorItemId.value = undefined;
  editorVisible.value = true;
};

const openEditItem = (it: PvfItem) => {
  editorMode.value = 'edit';
  editorKind.value = resolveItemKind(it);
  editorItemId.value = Number(it.id);
  editorVisible.value = true;
};

const openCopyItem = (it: PvfItem) => {
  editorMode.value = 'copy';
  editorKind.value = resolveItemKind(it);
  editorItemId.value = Number(it.id);
  editorVisible.value = true;
};

const handleDeleteItem = (it: PvfItem) => {
  const kind = resolveItemKind(it);
  Modal.confirm({
    title: `删除 PVF 物品 #${it.id}`,
    content: `确定从 PVF 中移除「${it.name || it.id}」，并在后台异步重启运行中的游戏频道？此操作会立即修改服务端 Script.pvf。`,
    onOk: async () => {
      const msgId = `pvf-del-sse-${it.id}`;
      Message.loading({ id: msgId, content: '正在连接服务端删除 PVF 条目...', duration: 0 });
      try {
        const res = await runPvfSse<any>(
          `/api/v1/pvf/item/${kind}/${it.id}/stream`,
          { method: 'DELETE' },
          (p) => {
            Message.loading({ id: msgId, content: `[${p.percent}%] ${p.message}`, duration: 0 });
          }
        );
        Message.success({
          id: msgId,
          content: res?.message || '已删除并应用到服务端 PVF，频道正在后台异步重启',
          duration: 4000,
        });
        await loadPvfInfo();
        await loadList();
      } catch (e: any) {
        Message.error({ id: msgId, content: e?.message || '删除失败', duration: 4000 });
      }
    },
  });
};

const onEditorSaved = async () => {
  await loadPvfInfo();
  await loadList();
};

const downloadAsset = async (url: string, filename: string, isPvf: boolean) => {
  const flag = isPvf ? downloadingPvf : downloadingImagePacks;
  if (flag.value) return;
  flag.value = true;
  try {
    const token = localStorage.getItem('token');
    const base = (import.meta.env.VITE_API_URL || '').replace(/\/$/, '');
    const res = await fetch(`${base}${url}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
    if (!res.ok) {
      throw new Error(`下载失败 (${res.status})`);
    }
    const blob = await res.blob();
    const link = document.createElement('a');
    const objectUrl = URL.createObjectURL(blob);
    link.href = objectUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(objectUrl);
  } catch (e: any) {
    Message.error(e?.message || '下载失败');
  } finally {
    flag.value = false;
  }
};

let kwTimer: number | null = null;
const onKeywordInput = () => {
  page.value = 1;
  if (kwTimer) window.clearTimeout(kwTimer);
  kwTimer = window.setTimeout(() => {
    loadList();
  }, 300);
};

const onSelectCategory = (key: string) => {
  selectedCategoryKey.value = key;
  page.value = 1;
  loadList();
};

const onPageChange = (p: number) => {
  page.value = p;
  loadList();
};

// hover detail panel
const hoverItem = ref<PvfItem | null>(null);
const hoverPos = ref({ x: 0, y: 0 });
const updateHoverPos = (evt: MouseEvent) => {
  hoverPos.value = { x: evt.clientX + 16, y: evt.clientY + 16 };
};

// upload
const fileInput = ref<HTMLInputElement | null>(null);
const uploading = ref(false);
const pvfUploadProgress = ref(0);
const pvfUploadText = computed(() => pvfUploadProgress.value >= 100
  ? '正在解析 PVF 并重启游戏频道'
  : `正在上传 ${pvfUploadProgress.value}%`);
const imagePackInput = ref<HTMLInputElement | null>(null);
const uploadingImagePacks = ref(false);
const imagePackProgress = ref(0);
const imagePackUploadText = computed(() => imagePackProgress.value >= 100
  ? '正在解析并启用资源'
  : `正在上传 ${imagePackProgress.value}%`);

const selectImagePacks = () => {
  if (imagePackStatus.value?.canUpload) imagePackInput.value?.click();
};

const handleImagePackUpload = async (event: Event) => {
  const target = event.target as HTMLInputElement;
  const file = target.files?.[0];
  if (!file) return;
  try {
    if (!file.name.toLowerCase().endsWith('.zip')) {
      Message.warning('请选择 ZIP 格式的 ImagePacks2 文件');
      return;
    }
    if (!file.size) {
      Message.warning('ZIP 文件为空，请重新选择');
      return;
    }
    if (imagePackStatus.value?.maxUploadBytes && file.size > imagePackStatus.value.maxUploadBytes) {
      Message.warning('ZIP 文件超过允许的上传大小');
      return;
    }
    uploadingImagePacks.value = true;
    imagePackProgress.value = 0;
    const data = new FormData();
    data.append('file', file);
    const res = await Request.post<ImagePackStatus>('/api/v1/pvf/imagepacks/upload', data, {
      timeout: 0,
      onUploadProgress: progress => {
        if (progress.total) imagePackProgress.value = Math.round(progress.loaded * 100 / progress.total);
      }
    });
    imagePackStatus.value = { ...res.data, canUpload: true };
    refreshImagePackIcons(res.data.revision);
    if (res.data.warning) {
      Modal.warning({ title: 'ImagePacks2 已更新', content: res.data.warning });
    } else {
      Message.success(`ImagePacks2 已更新，共 ${res.data.packCount} 个 NPK 文件`);
    }
  } catch (e: any) {
    // The request interceptor displays the server's error.
  } finally {
    uploadingImagePacks.value = false;
    target.value = '';
  }
};

const selectPvfFile = () => {
  if (!pvfInfo.value.canUpload) return;
  fileInput.value?.click();
};

const handleFileUpload = async (event: Event) => {
  const target = event.target as HTMLInputElement;
  const file = target.files?.[0];
  if (!file) return;

  try {
    if (!file.name.toLowerCase().endsWith('.pvf') || !file.size) {
      Message.warning('请选择非空的 PVF 文件');
      return;
    }
    if (file.size >= 2147483647) {
      Message.warning('PVF 文件过大，当前解析器无法读取');
      return;
    }
    uploading.value = true;
    pvfUploadProgress.value = 0;
    const data = new FormData();
    data.append('file', file);
    const res = await Request.post<PvfUploadResult>('/api/v1/pvf/upload', data, {
      timeout: 0,
      onUploadProgress: progress => {
        if (progress.total) pvfUploadProgress.value = Math.round(progress.loaded * 100 / progress.total);
      }
    });
    if (res.data.failed.length) {
      Modal.warning({
        title: 'PVF 已更新，部分频道重启失败',
        content: `请在频道管理中检查：${res.data.failed.map(item => `${item.process}（${item.message}）`).join('；')}`
      });
    } else if (!res.data.runningCount) {
      Message.info('PVF 已更新，没有正在运行的游戏频道，下次启动时生效');
    } else {
      Message.success(`PVF 已更新，已触发 ${res.data.restarted.length} 个游戏频道重启`);
    }
    await loadPvfInfo();
    await loadList();
  } catch (e: any) {
    // The request interceptor displays the server's error.
  } finally {
    uploading.value = false;
    // reset input so selecting the same file again triggers change
    target.value = '';
  }
};

const rootEl = ref<HTMLElement | null>(null);
const headerEl = ref<HTMLElement | null>(null);
const alertEl = ref<HTMLElement | null>(null);
const toolbarEl = ref<HTMLElement | null>(null);
const paginationEl = ref<HTMLElement | null>(null);
const bodyEl = ref<HTMLElement | null>(null);
const leftTitleEl = ref<HTMLElement | null>(null);

const leftScrollH = ref<number>(360);
const rightScrollH = ref<number>(360);

const measureHeights = () => {
  // 以 pvf-body 的实际高度为准（它就是“剩余空间”）
  const body = bodyEl.value;
  if (!body) return;

  const bodyH = Math.max(200, Math.floor(body.getBoundingClientRect().height));

  const leftTitleH = leftTitleEl.value?.getBoundingClientRect().height ?? 0;
  leftScrollH.value = Math.max(160, Math.floor(bodyH - leftTitleH));

  const toolbarH = toolbarEl.value?.getBoundingClientRect().height ?? 0;
  const paginationH = paginationEl.value?.getBoundingClientRect().height ?? 0;

  // right 本身有 padding(12*2)；scrollbar/pagination/toolbar 都在 right 内，
  // bodyH 已经包含 right 的 padding，因此要减掉它以得到内容可用高度。
  const rightPadding = 24;
  const rightContentH = Math.max(160, bodyH - rightPadding);
  rightScrollH.value = Math.max(160, Math.floor(rightContentH - toolbarH - paginationH));
};

let rafId: number | null = null;
const scheduleMeasure = () => {
  if (rafId != null) cancelAnimationFrame(rafId);
  rafId = requestAnimationFrame(() => {
    rafId = null;
    measureHeights();
  });
};

let ro: ResizeObserver | null = null;

onMounted(async () => {
  await nextTick();
  measureHeights();

  // 监听高度变化（窗口 resize、tab 切换、字体加载、alert 折行等）
  ro = new ResizeObserver(() => scheduleMeasure());
  const observeEl = (target: any) => {
    const el = target?.$el ?? target;
    if (el instanceof Element) ro?.observe(el);
  };
  observeEl(rootEl.value);
  observeEl(bodyEl.value);
  observeEl(headerEl.value);
  observeEl(alertEl.value);
  observeEl(toolbarEl.value);
  observeEl(paginationEl.value);

  window.addEventListener('resize', scheduleMeasure);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', scheduleMeasure);
  if (rafId != null) cancelAnimationFrame(rafId);
  if (ro) {
    ro.disconnect();
    ro = null;
  }
});

onMounted(async () => {
  try {
    await loadImagePackStatus();
  } catch (e: any) {
    // The request interceptor displays the server's error.
  }
  try {
    await loadPvfInfo();
  } catch (e: any) {
    Message.error(e?.message || 'PVF信息加载失败');
  }
  await loadList();
});
</script>

<template>
  <div ref="rootEl" class="pvf-page" @mousemove="updateHoverPos">
    <div ref="headerEl" class="pvf-header">
      <div class="pvf-heading">
        <div class="pvf-title">PVF 管理</div>
        <div class="pvf-sub">
          当前PVF：{{ pvfInfo.size }} · 装备：{{ pvfInfo.equipmentCount }} · 道具：{{ pvfInfo.itemCount }}
          <span v-if="uploading"> · {{ pvfUploadText }}</span>
        </div>
        <div v-if="pvfInfoLoaded && (pvfInfo.error || !pvfInfo.gameAvailable)" class="pvf-sub">
          {{ pvfInfo.error || '未发现可管理的游戏服务，无法上传 PVF' }}
        </div>
        <div class="pvf-sub">
          ImagePacks2：{{ !imagePackStatus ? '加载中' : imagePackStatus.available ? `${imagePackStatus.packCount} 个 NPK 文件` : '未配置' }}
          <span v-if="uploadingImagePacks"> · {{ imagePackUploadText }}</span>
        </div>
        <div v-if="imagePackStatus?.warning" class="pvf-sub">{{ imagePackStatus.warning }}</div>
      </div>
      <div class="pvf-actions">
        <a-button
          v-if="pvfInfo.available"
          :loading="downloadingPvf"
          @click="downloadAsset('/api/v1/pvf/download', 'Script.pvf', true)"
        >
          下载 PVF
        </a-button>
        <a-button
          v-if="imagePackStatus?.available"
          :loading="downloadingImagePacks"
          @click="downloadAsset('/api/v1/pvf/imagepacks/download', 'ImagePacks2.zip', false)"
        >
          下载 ImagePacks2
        </a-button>
        <a-button
          v-if="pvfInfo.canUpload && pvfInfo.available"
          type="outline"
          @click="openCreateItem"
        >
          新增物品
        </a-button>
        <a-tooltip content="支持包含 ImagePacks2 文件夹或直接包含其内容的 ZIP；校验成功后新的 NPK 会替换旧图标资源，其他文件保留。">
          <a-button :loading="uploadingImagePacks" :disabled="!imagePackStatus?.canUpload || uploading" @click="selectImagePacks">
            上传 ImagePacks2 ZIP
          </a-button>
        </a-tooltip>
        <input ref="imagePackInput" type="file" accept=".zip,application/zip" style="display: none" @change="handleImagePackUpload" />
        <a-button type="primary" :loading="uploading" :disabled="!pvfInfo.canUpload || uploadingImagePacks" @click="selectPvfFile">
          上传新PVF
        </a-button>
        <input ref="fileInput" type="file" accept=".pvf" style="display: none" @change="handleFileUpload" />
      </div>
    </div>

    <a-alert
      ref="alertEl"
      type="warning"
      :show-icon="true"
      class="pvf-alert"
    >
      <template #title>注意</template>
      上传新的 PVF 会替换游戏版本文件并重启正在运行的频道，在线玩家会断开；仅最高管理员可操作。
    </a-alert>

    <div ref="bodyEl" class="pvf-body">
      <div class="left">
        <div ref="leftTitleEl" class="left-title">分类</div>
        <a-scrollbar
          class="left-scroll"
          :style="{ height: (leftScrollH - 26) + 'px' , overflow: 'auto' }"
        >
          <div class="menu-content">
            <div class="category-item" :class="{ active: selectedCategoryKey === allCategory.key }" @click="onSelectCategory(allCategory.key)">
              全部分类
            </div>

            <div class="category-group" v-for="g in categoryGroups" :key="g.key">
              <div class="category-group-header" @click="groupOpen[g.key] = !groupOpen[g.key]">
                <span>{{ g.label }}</span>
                <span class="chevron">{{ groupOpen[g.key] ? '▾' : '▸' }}</span>
              </div>

              <div v-show="groupOpen[g.key]" class="category-group-body">
                <div
                  v-for="c in g.children"
                  :key="c.key"
                  class="category-item"
                  :class="{ active: selectedCategoryKey === c.key }"
                  @click="onSelectCategory(c.key)"
                >
                  {{ c.label }}
                </div>
              </div>
            </div>
          </div>
        </a-scrollbar>
      </div>

      <div class="right">
        <div ref="toolbarEl" class="toolbar">
          <a-input
            v-model="keyword"
            allow-clear
            placeholder="搜索名称或ID"
            style="width: 320px"
            @input="onKeywordInput"
          />
          <div class="count">共 {{ total }} 条</div>
        </div>

        <a-scrollbar
          class="list-scroll"
          :style="{ height: (rightScrollH - 24) + 'px', overflow: 'auto' }"
        >
          <div v-if="loading" class="state">加载中...</div>
          <div v-else-if="list.length === 0" class="state">暂无数据</div>

          <div v-else class="item-list">
            <div
              v-for="it in list"
              :key="it.id"
              class="item-row"
              @mouseenter="hoverItem = it"
              @mouseleave="hoverItem = null"
            >
              <div class="item-icon">
                <ItemImg :icon="(it.icon || { path: '', index: 0 })" :icon-marks="it.iconMarks" :rarity="it.rarity ?? 0" />
              </div>

              <div class="item-main">
                <div
                  class="item-name"
                  :style="
                    it.rarity === 6
                      ? { backgroundImage: rarityGradient(it.rarity), WebkitBackgroundClip: 'text', WebkitTextFillColor: 'transparent' }
                      : { color: rarityColor(it.rarity) }
                  "
                >
                  {{ it.name || '未命名' }}
                </div>

                <div class="item-sub">
                  <span>Lv. {{ it.minimumLevel ?? 1 }}</span>
                  <span class="dot">·</span>
                  <span>{{ getTypeText(it) || '未知类型' }}</span>
                  <template v-if="getJobText(it)">
                    <span class="dot">·</span>
                    <span class="job">{{ getJobText(it) }}</span>
                  </template>
                </div>
              </div>

              <div class="item-meta">
                <div class="id">#{{ it.id }}</div>
                <div class="kind">{{ (it.type || '').toUpperCase() }}</div>
              </div>
              <div v-if="pvfInfo.canUpload" class="item-row-actions" @click.stop>
                <a-button size="mini" @click="openEditItem(it)">编辑</a-button>
                <a-button size="mini" type="outline" @click="openCopyItem(it)">复制</a-button>
                <a-button size="mini" status="danger" @click="handleDeleteItem(it)">删除</a-button>
              </div>
            </div>
          </div>
        </a-scrollbar>

        <div ref="paginationEl" class="pagination">
          <a-pagination
            :current="page"
            :page-size="pageSize"
            :total="total"
            :show-jumper="true"
            @change="onPageChange"
          />
        </div>
      </div>

      <ItemTooltip v-if="hoverItem" :item="hoverItem" :x="hoverPos.x" :y="hoverPos.y" />
    </div>
    <PvfItemEditorModal
      v-model:visible="editorVisible"
      :mode="editorMode"
      :kind="editorKind"
      :item-id="editorItemId"
      @saved="onEditorSaved"
    />
  </div>
</template>

<style scoped lang="less">
.pvf-page {
  padding: 12px;
  height: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.pvf-header {
  flex: none;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 10px;
}

.pvf-heading { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.pvf-sub { color: #94a3b8; font-size: 12px; }
.pvf-actions { margin-left: auto; display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }

.pvf-alert {
  flex: none;
  margin-bottom: 12px;
}

.pvf-body {
  flex: 1;
  display: flex;
  gap: 12px;
  min-height: 0;
  overflow: hidden;
}

.left {
  flex: none;
  width: 220px;
  background: #111827;
  border: 1px solid #1f2937;
  border-radius: 10px;
  padding: 12px;
  box-sizing: border-box;
  color: #e5e7eb;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.left-scroll {
  flex: 1;
  min-height: 0;

  /* 让 Arco Scrollbar 在 flex 容器里真正占满并接管滚动 */
  :deep(.arco-scrollbar) {
    height: 100%;
  }
  :deep(.arco-scrollbar-container) {
    height: 100%;
    overflow: auto; /* 关键：必须可滚动，Arco 才会渲染自己的滚动条 */
  }
  :deep(.arco-scrollbar-content) {
    min-height: 100%;
  }
}

.pvf-page :deep(.menu-content) {
  padding: 2px;
  border-radius: 8px;
}

.pvf-page :deep(.menu-content .category-item) {
  padding: 6px 8px;
  border-radius: 6px;
  cursor: pointer;
  color: #d1d5db;
  margin-top: 4px;
  user-select: none;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.pvf-page :deep(.menu-content .category-item:hover) {
  background: #1f2937;
}

.pvf-page :deep(.menu-content .category-item.active) {
  background: #334155;
  color: #fff;
}

.pvf-page :deep(.menu-content .category-group) {
  margin-top: 10px;
}

.pvf-page :deep(.menu-content .category-group-header) {
  display: flex;
  justify-content: space-between;
  font-weight: 600;
  padding: 6px 8px;
  cursor: pointer;
  background: rgba(255, 255, 255, 0.06);
  border-radius: 6px;
  user-select: none;
}

.pvf-page :deep(.menu-content .category-group-body) {
  margin-top: 6px;
}

/* 子分类缩进（仅分组内的分类项） */
.pvf-page :deep(.menu-content .category-group-body .category-item) {
  padding-left: 18px;
}

.pvf-page :deep(.menu-content .chevron) {
  color: #9ca3af;
}

/* 右侧列表滚动区 */
.list-scroll {
  flex: 1;
  min-height: 0;

  :deep(.arco-scrollbar) {
    height: 100%;
    width: 100%;
  }
  :deep(.arco-scrollbar-container) {
    height: 100%;
    width: 100%;
    overflow: auto;
  }
  :deep(.arco-scrollbar-content) {
    min-height: 100%;
    width: 100%;
  }
}

.right {
  flex: 1;
  background: #0b1220;
  border: 1px solid #1f2937;
  border-radius: 10px;
  padding: 12px;
  box-sizing: border-box;
  min-width: 0;
  color: #e5e7eb;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.toolbar {
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.count {
  color: #94a3b8;
  font-size: 12px;
}

.state {
  padding: 24px;
  text-align: center;
  color: #94a3b8;
}

.item-list {
  padding-right: 6px;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border-radius: 10px;
  background: #111827;
  border: 1px solid transparent;
  margin-bottom: 10px;
  transition: all 0.15s ease;
}

.item-row:hover {
  border-color: #334155;
  background: #0f172a;
}

.item-icon {
  flex: none;
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.item-name {
  font-size: 14px;
  font-weight: 650;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-sub {
  font-size: 12px;
  color: #b5b8c5;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-sub .dot {
  margin: 0 6px;
  color: #64748b;
}

.item-sub .job {
  color: #cbd5f5;
}

.item-meta {
  flex: none;
  min-width: 70px;
  text-align: right;
  color: #94a3b8;
  font-size: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.item-row-actions {
  flex: none;
  display: flex;
  gap: 6px;
  align-items: center;
}

.pagination {
  flex: none;
  margin-top: 10px;
  display: flex;
  justify-content: flex-end;

  :deep(.arco-pagination) {
    color: #cbd5e1;
  }

  /* 页码按钮 */
  :deep(.arco-pagination-item),
  :deep(.arco-pagination-prev),
  :deep(.arco-pagination-next),
  :deep(.arco-pagination-jumper-button) {
    background: rgba(255, 255, 255, 0.06);
    border: 1px solid rgba(148, 163, 184, 0.25);
    color: #e5e7eb;
  }

  :deep(.arco-pagination-item:hover),
  :deep(.arco-pagination-prev:hover),
  :deep(.arco-pagination-next:hover),
  :deep(.arco-pagination-jumper-button:hover) {
    background: rgba(255, 255, 255, 0.10);
    border-color: rgba(148, 163, 184, 0.45);
  }

  /* 当前页 */
  :deep(.arco-pagination-item-active) {
    background: rgba(56, 189, 248, 0.18);
    border-color: rgba(56, 189, 248, 0.55);
    color: #e5e7eb;
  }

  /* 禁用状态 */
  :deep(.arco-pagination-item-disabled),
  :deep(.arco-pagination-prev-disabled),
  :deep(.arco-pagination-next-disabled) {
    opacity: 0.45;
  }

  /* jumper 输入框 */
  :deep(.arco-pagination-jumper input),
  :deep(.arco-pagination-jumper .arco-input-wrapper),
  :deep(.arco-pagination-jumper .arco-input) {
    background: rgba(15, 23, 42, 0.6);
    border-color: rgba(148, 163, 184, 0.25);
    color: #e5e7eb;
  }

  :deep(.arco-pagination-jumper input::placeholder) {
    color: rgba(203, 213, 225, 0.55);
  }
}

</style>
