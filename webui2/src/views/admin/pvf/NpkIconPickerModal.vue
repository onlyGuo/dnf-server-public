<script setup lang="ts">
import { ref, watch } from 'vue';
import Request from '../../../api/Request';
import { Message } from '@arco-design/web-vue';
import ItemImg from '../../../components/ItemImg.vue';

const props = defineProps<{
  visible: boolean;
  initialPath?: string;
  initialIndex?: number;
}>();

const emit = defineEmits<{
  (e: 'update:visible', v: boolean): void;
  (e: 'select', payload: { path: string; index: number }): void;
}>();

const prefix = ref('item/');
const keyword = ref('');
const loadingPaths = ref(false);
const loadingFrames = ref(false);
const imgPaths = ref<string[]>([]);
const selectedPath = ref('');
const frameCount = ref(0);
const selectedIndex = ref(0);

const loadPaths = async () => {
  loadingPaths.value = true;
  try {
    const res = await Request.get<{ paths: string[] }>('/api/v1/pvf/imagepacks/assets', {
      params: { keyword: keyword.value.trim(), prefix: prefix.value.trim(), limit: 150 },
    });
    imgPaths.value = res.data?.paths || [];
  } catch (e: any) {
    Message.error(e?.message || '加载图标资源列表失败');
  } finally {
    loadingPaths.value = false;
  }
};

const selectPath = async (p: string) => {
  selectedPath.value = p;
  loadingFrames.value = true;
  try {
    const res = await Request.get<{ path: string; count: number }>('/api/v1/pvf/imagepacks/frames', {
      params: { path: p },
    });
    frameCount.value = Math.min(Number(res.data?.count || 0), 160);
    if (selectedIndex.value >= frameCount.value) {
      selectedIndex.value = 0;
    }
  } catch (e: any) {
    frameCount.value = 0;
  } finally {
    loadingFrames.value = false;
  }
};

watch(
  () => props.visible,
  async (v) => {
    if (!v) return;
    selectedPath.value = props.initialPath || '';
    selectedIndex.value = props.initialIndex ?? 0;
    await loadPaths();
    if (selectedPath.value) {
      await selectPath(selectedPath.value);
    }
  }
);

const confirm = () => {
  if (!selectedPath.value) {
    Message.warning('请先选择一个 .img 资源');
    return;
  }
  emit('select', { path: selectedPath.value, index: selectedIndex.value });
  emit('update:visible', false);
};
</script>

<template>
  <a-modal
    :visible="visible"
    title="从 ImagePacks2 选择图标"
    :width="880"
    @cancel="emit('update:visible', false)"
    @ok="confirm"
    ok-text="使用选中图标"
  >
    <div class="picker-bar">
      <a-input v-model="prefix" placeholder="路径前缀（如 item/）" style="width: 180px" @press-enter="loadPaths" />
      <a-input-search
        v-model="keyword"
        placeholder="输入关键字过滤 .img 路径（如 sword、coat、title）"
        style="flex: 1"
        allow-clear
        @search="loadPaths"
        @press-enter="loadPaths"
      />
      <a-button type="primary" :loading="loadingPaths" @click="loadPaths">搜索</a-button>
    </div>

    <div class="picker-body">
      <div class="picker-left">
        <a-spin :loading="loadingPaths" style="width: 100%">
          <div v-if="imgPaths.length === 0" class="picker-empty">未找到匹配的 .img 文件</div>
          <div
            v-for="p in imgPaths"
            :key="p"
            class="img-path-item"
            :class="{ active: selectedPath === p }"
            @click="selectPath(p)"
          >
            {{ p }}
          </div>
        </a-spin>
      </div>
      <div class="picker-right">
        <div v-if="!selectedPath" class="picker-empty">请在左侧选择一个 .img 资源查看帧列表</div>
        <a-spin v-else :loading="loadingFrames" style="width: 100%">
          <div class="frame-header">
            <span class="frame-path">{{ selectedPath }}</span>
            <span class="frame-count">共 {{ frameCount }} 帧（当前第 {{ selectedIndex }} 帧）</span>
          </div>
          <div class="frame-grid">
            <div
              v-for="idx in frameCount"
              :key="idx - 1"
              class="frame-cell"
              :class="{ active: selectedIndex === idx - 1 }"
              @click="selectedIndex = idx - 1"
            >
              <ItemImg :icon="{ path: selectedPath, index: idx - 1 }" :rarity="0" />
              <div class="frame-idx">#{{ idx - 1 }}</div>
            </div>
          </div>
        </a-spin>
      </div>
    </div>
  </a-modal>
</template>

<style scoped>
.picker-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
.picker-body {
  display: flex;
  gap: 12px;
  height: 440px;
}
.picker-left {
  width: 320px;
  border: 1px solid var(--color-border-2);
  border-radius: 8px;
  overflow: auto;
  padding: 6px;
}
.picker-right {
  flex: 1;
  border: 1px solid var(--color-border-2);
  border-radius: 8px;
  overflow: auto;
  padding: 10px;
}
.img-path-item {
  padding: 6px 8px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 12px;
  word-break: break-all;
}
.img-path-item:hover {
  background: var(--color-fill-2);
}
.img-path-item.active {
  background: rgba(var(--primary-6), 0.16);
  color: rgb(var(--primary-6));
  font-weight: 600;
}
.frame-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
  font-size: 12px;
}
.frame-path {
  font-weight: 600;
}
.frame-count {
  color: var(--color-text-3);
}
.frame-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(54px, 1fr));
  gap: 8px;
}
.frame-cell {
  border: 1px solid var(--color-border-2);
  border-radius: 6px;
  padding: 6px 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  cursor: pointer;
}
.frame-cell:hover {
  border-color: rgb(var(--primary-5));
}
.frame-cell.active {
  border-color: rgb(var(--primary-6));
  background: rgba(var(--primary-6), 0.14);
}
.frame-idx {
  font-size: 11px;
  color: var(--color-text-3);
}
.picker-empty {
  padding: 32px;
  text-align: center;
  color: var(--color-text-3);
}
</style>
