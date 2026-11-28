<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { Message, Modal } from '@arco-design/web-vue';
import { SanctionApi, type PunishTypeOption, type SanctionItem } from '../api/sanction';

const props = defineProps<{
  visible: boolean;
  mId?: number;
  accountname?: string;
  characNo?: number;
  characName?: string;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'changed'): void;
}>();

const loading = ref(false);
const submitting = ref(false);
const releasing = ref(false);
const includeHackLogs = ref(true);
const items = ref<SanctionItem[]>([]);
const presets = ref<PunishTypeOption[]>([]);

const form = reactive({
  punishType: 11,
  customType: undefined as number | undefined,
  useCustomType: false,
  durationHours: 72,
  permanent: false,
  reason: 'GM后台手动制裁',
  kickIfOnline: false,
});

const durationChips = [
  { label: '24 小时', hours: 24 },
  { label: '3 天', hours: 72 },
  { label: '7 天', hours: 168 },
  { label: '30 天', hours: 720 },
];

const targetTitle = computed(() => {
  if (props.characName) {
    return `制裁与解封 · 角色 ${props.characName}${props.accountname ? `（账号 ${props.accountname}）` : ''}`;
  }
  return `制裁与解封 · 账号 ${props.accountname || `#${props.mId || ''}`}`;
});

const effectivePunishType = computed(() => {
  if (form.useCustomType && form.customType) {
    return Number(form.customType);
  }
  return Number(form.punishType);
});

const selectedPreset = computed(() => presets.value.find((p) => p.punishType === form.punishType));

const loadData = async () => {
  if (!props.mId || props.mId <= 0) return;
  loading.value = true;
  try {
    const res = await SanctionApi.list({ mId: props.mId, includeHackLogs: true });
    items.value = res.data?.items || [];
    if (res.data?.punishTypes?.length) {
      presets.value = res.data.punishTypes;
    }
  } catch (e: any) {
    Message.error(e?.message || '读取制裁状态失败');
  } finally {
    loading.value = false;
  }
};

watch(
  () => [props.visible, props.mId],
  ([visible]) => {
    if (visible) {
      loadData();
    }
  }
);

watch(
  () => form.punishType,
  (val) => {
    if (val === 1) {
      form.kickIfOnline = true;
    }
    const preset = presets.value.find((p) => p.punishType === val);
    if (preset && preset.defaultHours > 0) {
      form.durationHours = preset.defaultHours;
    }
  }
);

const close = () => emit('update:visible', false);

const releaseSingle = async (item: SanctionItem) => {
  releasing.value = true;
  try {
    const res = await SanctionApi.release(item.category, item.keys);
    const sync = res.data?.syncStatus;
    Message.success(`已解除「${item.typeName}」${sync && sync.startsWith('punish-cleared') ? '，在线状态已同步' : ''}`);
    await loadData();
    emit('changed');
  } catch (e: any) {
    Message.error(e?.message || '解除失败');
  } finally {
    releasing.value = false;
  }
};

const releaseAllForAccount = () => {
  if (!props.mId) return;
  Modal.confirm({
    title: '一键解除该账号全部制裁与限制',
    content: `将清除账号 ${props.accountname || props.mId} 在制裁表、封号表、交易限制表、商城限购及${includeHackLogs.value ? '反外挂计数日志中的全部记录，并同步在线状态' : '相关制裁表中的记录'}。确认继续吗？`,
    okText: '确认全部解除',
    cancelText: '取消',
    onOk: async () => {
      releasing.value = true;
      try {
        const res = await SanctionApi.releaseAccount(props.mId!, includeHackLogs.value);
        const cnt = res.data?.releasedCount ?? 0;
        const sync = res.data?.syncStatus;
        Message.success(`已解除 ${cnt} 条记录${sync && String(sync).startsWith('punish-cleared') ? '，游戏内存状态已实时清除' : ''}`);
        await loadData();
        emit('changed');
      } catch (e: any) {
        Message.error(e?.message || '一键解除失败');
      } finally {
        releasing.value = false;
      }
    },
  });
};

const submitApply = async () => {
  if (!props.mId && !props.characNo) return;
  const pType = effectivePunishType.value;
  if (!pType || pType <= 0) {
    Message.warning('请选择或输入有效的制裁类型编号');
    return;
  }
  submitting.value = true;
  try {
    const res = await SanctionApi.apply({
      mId: props.mId,
      characNo: props.characNo,
      punishType: pType,
      durationHours: form.durationHours,
      permanent: form.permanent,
      reason: form.reason,
      kickIfOnline: form.kickIfOnline,
    });
    const sync = res.data?.syncStatus;
    const syncTip =
      sync === 'kicked'
        ? '，已将在线账号踢下线'
        : sync && String(sync).startsWith('punish-set')
        ? '，已实时同步限制至在线角色'
        : '';
    Message.success(`已下发「${res.data?.typeName || pType}」${syncTip}`);
    await loadData();
    emit('changed');
  } catch (e: any) {
    Message.error(e?.message || '制裁执行失败');
  } finally {
    submitting.value = false;
  }
};
</script>

<template>
  <a-modal
    :visible="visible"
    :title="targetTitle"
    :width="820"
    :footer="false"
    @cancel="close"
  >
    <div class="sanction-modal-body">
      <div class="sanction-section">
        <div class="sanction-section-head">
          <div>
            <span class="section-title">当前生效的制裁 / 限制记录</span>
            <a-tag :color="items.length > 0 ? 'red' : 'green'" size="small" style="margin-left: 8px;">
              {{ items.length > 0 ? `共 ${items.length} 条` : '当前无限制' }}
            </a-tag>
          </div>
          <a-space>
            <span class="mini-label">含反外挂日志</span>
            <a-switch v-model="includeHackLogs" size="small" />
            <a-button size="small" @click="loadData" :loading="loading">刷新</a-button>
            <a-button
              size="small"
              type="primary"
              status="success"
              :disabled="items.length === 0"
              :loading="releasing"
              @click="releaseAllForAccount"
            >
              一键全部解除
            </a-button>
          </a-space>
        </div>

        <a-table
          :data="items"
          :loading="loading"
          :pagination="false"
          size="small"
          :scroll="{ y: 200 }"
        >
          <template #empty>
            <div style="padding: 18px; color: var(--color-text-3);">该账号当前没有任何制裁或交易/删号/外挂限制记录</div>
          </template>
          <template #columns>
            <a-table-column title="类型" :width="150">
              <template #cell="{ record }">
                <a-tag :color="record.category === 'HACK_LOG' ? 'orangered' : 'red'">
                  {{ record.typeName }}
                </a-tag>
              </template>
            </a-table-column>
            <a-table-column title="来源表 / 详情">
              <template #cell="{ record }">
                <div class="detail-main">{{ record.detail || '--' }}</div>
                <div class="detail-sub">{{ record.sourceTable }}{{ record.reason ? ` · ${record.reason}` : '' }}</div>
              </template>
            </a-table-column>
            <a-table-column title="有效期至" data-index="endTime" :width="155" />
            <a-table-column title="操作" :width="90" align="center">
              <template #cell="{ record }">
                <a-button size="mini" status="success" :loading="releasing" @click="releaseSingle(record)">
                  解除
                </a-button>
              </template>
            </a-table-column>
          </template>
        </a-table>
      </div>

      <div class="sanction-section apply-box">
        <div class="sanction-section-head">
          <span class="section-title">新增账号制裁（对账号下所有角色生效）</span>
          <a-tag color="arcoblue" size="small">账号 UID: {{ mId || '--' }}</a-tag>
        </div>

        <a-form :model="form" layout="vertical" size="small">
          <a-row :gutter="12">
            <a-col :span="12">
              <a-form-item label="制裁类型">
                <a-select v-model="form.punishType" :disabled="form.useCustomType">
                  <a-option
                    v-for="opt in presets"
                    :key="opt.punishType"
                    :value="opt.punishType"
                    :label="`${opt.name} (type=${opt.punishType})`"
                  />
                </a-select>
              </a-form-item>
            </a-col>
            <a-col :span="12">
              <a-form-item label="自定义类型编号（可选）">
                <div class="inline-pair">
                  <a-checkbox v-model="form.useCustomType">手动指定</a-checkbox>
                  <a-input-number
                    v-model="form.customType"
                    :disabled="!form.useCustomType"
                    :min="1"
                    :max="999"
                    placeholder="如 11 / 1"
                    style="flex: 1;"
                  />
                </div>
              </a-form-item>
            </a-col>
          </a-row>

          <div v-if="selectedPreset && !form.useCustomType" class="preset-hint">
            {{ selectedPreset.description }}
          </div>

          <a-row :gutter="12" style="margin-top: 8px;">
            <a-col :span="14">
              <a-form-item label="制裁时长">
                <div class="inline-pair">
                  <a-input-number
                    v-model="form.durationHours"
                    :disabled="form.permanent"
                    :min="1"
                    :max="87600"
                    style="width: 130px;"
                  >
                    <template #suffix>小时</template>
                  </a-input-number>
                  <a-button
                    v-for="chip in durationChips"
                    :key="chip.hours"
                    size="mini"
                    :type="!form.permanent && form.durationHours === chip.hours ? 'primary' : 'secondary'"
                    @click="form.permanent = false; form.durationHours = chip.hours"
                  >
                    {{ chip.label }}
                  </a-button>
                  <a-checkbox v-model="form.permanent">永久</a-checkbox>
                </div>
              </a-form-item>
            </a-col>
            <a-col :span="10">
              <a-form-item label="在线处理">
                <div class="inline-pair" style="height: 28px;">
                  <a-switch v-model="form.kickIfOnline" size="small" />
                  <span class="mini-label">若账号在线立即踢下线（封号建议开启）</span>
                </div>
              </a-form-item>
            </a-col>
          </a-row>

          <a-form-item label="制裁备注 / 原因">
            <div class="inline-pair">
              <a-input v-model="form.reason" :max-length="100" placeholder="填写制裁原因（会记录至处罚历史）" />
              <a-button type="primary" status="danger" :loading="submitting" @click="submitApply">
                执行制裁
              </a-button>
            </div>
          </a-form-item>
        </a-form>
      </div>
    </div>
  </a-modal>
</template>

<style scoped>
.sanction-modal-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.sanction-section {
  background: #f8fafc;
  border: 1px solid #e6ebf2;
  border-radius: 10px;
  padding: 12px 14px;
}

.apply-box {
  background: #ffffff;
}

.sanction-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  gap: 8px;
  flex-wrap: wrap;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
}

.mini-label {
  font-size: 12px;
  color: #64748b;
}

.detail-main {
  font-size: 12px;
  color: #1e293b;
}

.detail-sub {
  font-size: 11px;
  color: #64748b;
}

.inline-pair {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  flex-wrap: wrap;
}

.preset-hint {
  font-size: 12px;
  color: #2563eb;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  border-radius: 6px;
  padding: 6px 10px;
}
</style>
