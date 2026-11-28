<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { Message, Modal } from '@arco-design/web-vue';
import { SanctionApi, type PunishTypeOption, type SanctionItem } from '../../../api/sanction';

const loading = ref(false);
const acting = ref(false);
const includeHackLogs = ref(true);
const superAdmin = ref(false);
const items = ref<SanctionItem[]>([]);
const presets = ref<PunishTypeOption[]>([]);
const summary = ref({
  totalActive: 0,
  memberPunishCount: 0,
  tradeLimitCount: 0,
  banCount: 0,
  hackLogCount: 0,
  ipPunishCount: 0,
  otherCount: 0,
});

const filters = reactive({
  keyword: '',
  category: '',
});

const categoryOptions = [
  { label: '全部分类', value: '' },
  { label: '账号主处罚 (member_punish_info)', value: 'MEMBER_PUNISH' },
  { label: '安全区处罚 (d_taiwan_secu)', value: 'SECU_PUNISH' },
  { label: '账号封禁表 (user_ban)', value: 'USER_BAN' },
  { label: '外挂处罚表 (member_punish_hack)', value: 'PUNISH_HACK' },
  { label: '一级自动制裁 (auto_punish_first)', value: 'AUTO_PUNISH_FIRST' },
  { label: '二级交易制裁 (auto_punish_second)', value: 'AUTO_PUNISH_SECOND' },
  { label: '疑似异常交易 (member_doubt_trade)', value: 'DOUBT_TRADE' },
  { label: '角色交易限额 (charac_trade_limit)', value: 'CHARAC_TRADE_LIMIT' },
  { label: '商城账号限购', value: 'CERASHOP_ACCOUNT' },
  { label: '商城角色限购', value: 'CERASHOP_CHARAC' },
  { label: '账号建角限制', value: 'CREATE_LIMIT' },
  { label: 'IP 创建角色限制', value: 'CREATE_LIMIT_IP' },
  { label: 'IP 黑名单制裁', value: 'IP_BLACKLIST' },
  { label: 'IP 监控制裁', value: 'IP_MONITOR' },
  { label: '反外挂异常计数 (dnf_hack_log)', value: 'HACK_LOG' },
  { label: '全服功能开关异常', value: 'RESTRICT_STATE' },
];

const applyOpen = ref(false);
const applyForm = reactive({
  mId: undefined as number | undefined,
  punishType: 11,
  durationHours: 72,
  permanent: false,
  reason: 'GM后台手动制裁',
  kickIfOnline: false,
});

const load = async () => {
  loading.value = true;
  try {
    const res = await SanctionApi.list({
      keyword: filters.keyword || undefined,
      category: filters.category || undefined,
      includeHackLogs: includeHackLogs.value,
    });
    summary.value = res.data.summary;
    presets.value = res.data.punishTypes || [];
    items.value = res.data.items || [];
    superAdmin.value = !!res.data.superAdmin;
  } catch (e: any) {
    Message.error(e?.message || '加载制裁列表失败');
  } finally {
    loading.value = false;
  }
};

const tagColor = (item: SanctionItem) => {
  if (item.category === 'HACK_LOG') return 'orangered';
  if (item.punishType === 1 || item.category === 'USER_BAN' || item.category === 'PUNISH_HACK') return 'magenta';
  if (item.category === 'IP_BLACKLIST' || item.category === 'IP_MONITOR') return 'purple';
  return 'red';
};

const releaseSingle = async (item: SanctionItem) => {
  acting.value = true;
  try {
    const res = await SanctionApi.release(item.category, item.keys);
    const sync = res.data?.syncStatus;
    Message.success(`已解除「${item.typeName}」${sync && String(sync).startsWith('punish-cleared') ? '，已同步在线内存' : ''}`);
    await load();
  } catch (e: any) {
    Message.error(e?.message || '解除制裁失败');
  } finally {
    acting.value = false;
  }
};

const releaseAccount = (item: SanctionItem) => {
  if (!item.mId) return;
  Modal.confirm({
    title: '一键解除账号全部制裁',
    content: `确定清除账号 ${item.accountname}（UID=${item.mId}）名下的全部处罚、交易限制、商城限购、建角限制及反外挂日志吗？`,
    okText: '确认全解',
    cancelText: '取消',
    onOk: async () => {
      acting.value = true;
      try {
        const res = await SanctionApi.releaseAccount(item.mId!, includeHackLogs.value);
        Message.success(`账号 ${item.accountname} 已清理 ${res.data?.releasedCount ?? 0} 条记录`);
        await load();
      } catch (e: any) {
        Message.error(e?.message || '解除账号制裁失败');
      } finally {
        acting.value = false;
      }
    },
  });
};

const releaseAll = () => {
  Modal.warning({
    title: '清空全服所有制裁与限制记录',
    content: '该操作会清空全服账号处罚、限制交易、封号记录、IP黑名单、限购/建角限制以及反外挂计数日志，并实时同步所有在线角色内存。确认执行吗？',
    hideCancel: false,
    okText: '确认全部解除',
    cancelText: '取消',
    onOk: async () => {
      acting.value = true;
      try {
        const res = await SanctionApi.releaseAll(includeHackLogs.value);
        Message.success(
          `全服已解除 ${res.data?.releasedCount ?? 0} 条制裁/限制记录，同步在线角色 ${res.data?.onlineSyncedCount ?? 0} 个`
        );
        await load();
      } catch (e: any) {
        Message.error(e?.message || '全部解除失败');
      } finally {
        acting.value = false;
      }
    },
  });
};

const submitApply = async () => {
  if (!applyForm.mId || applyForm.mId <= 0) {
    Message.warning('请填写目标账号 UID');
    return;
  }
  acting.value = true;
  try {
    await SanctionApi.apply({
      mId: applyForm.mId,
      punishType: applyForm.punishType,
      durationHours: applyForm.durationHours,
      permanent: applyForm.permanent,
      reason: applyForm.reason,
      kickIfOnline: applyForm.punishType === 1 || applyForm.kickIfOnline,
    });
    Message.success('制裁已生效');
    applyOpen.value = false;
    await load();
  } catch (e: any) {
    Message.error(e?.message || '制裁失败');
  } finally {
    acting.value = false;
  }
};

const selectedPresetDesc = computed(
  () => presets.value.find((p) => p.punishType === applyForm.punishType)?.description || ''
);

onMounted(load);
</script>

<template>
  <div class="page-shell sanctions-page">
    <div class="page-hero">
      <div>
        <h2 class="page-title">制裁管理中心</h2>
        <p class="page-subtitle">
          统一排查与解除账号封禁、限制交易（punish_type=11）、安全区制裁、自动风控、IP 黑名单、商城限购及反外挂日志，解除时同步清理在线角色内存。
        </p>
      </div>
      <a-space>
        <a-button type="primary" @click="applyOpen = true">
          <template #icon><icon-plus /></template>
          发起制裁
        </a-button>
        <a-button v-if="superAdmin" type="primary" status="success" :loading="acting" @click="releaseAll">
          <template #icon><icon-check-circle /></template>
          一键解除全部制裁
        </a-button>
      </a-space>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">当前活跃条目</div>
        <div class="kpi-value">{{ summary.totalActive }}</div>
      </div>
      <div class="kpi-card kpi-warn">
        <div class="kpi-label">限制交易 / 删号类</div>
        <div class="kpi-value">{{ summary.tradeLimitCount }}</div>
      </div>
      <div class="kpi-card kpi-danger">
        <div class="kpi-label">封号 / 外挂封禁类</div>
        <div class="kpi-value">{{ summary.banCount }}</div>
      </div>
      <div class="kpi-card kpi-info">
        <div class="kpi-label">反外挂日志 / IP 限制</div>
        <div class="kpi-value">{{ summary.hackLogCount + summary.ipPunishCount }}</div>
      </div>
    </div>

    <a-card class="filter-card">
      <div class="filter-bar">
        <a-input
          v-model="filters.keyword"
          placeholder="搜索账号、UID、角色名、IP、原因..."
          allow-clear
          style="width: 280px;"
          @press-enter="load"
        />
        <a-select v-model="filters.category" style="width: 260px;" @change="load">
          <a-option v-for="opt in categoryOptions" :key="opt.value" :value="opt.value" :label="opt.label" />
        </a-select>
        <div class="switch-item">
          <span>显示反外挂日志</span>
          <a-switch v-model="includeHackLogs" size="small" @change="load" />
        </div>
        <a-button type="primary" :loading="loading" @click="load">查询 / 刷新</a-button>
      </div>
    </a-card>

    <a-card class="table-card">
      <a-table :data="items" :loading="loading" :pagination="{ pageSize: 15, showTotal: true }">
        <template #empty>
          <div style="padding: 36px 0; color: var(--color-text-3);">
            当前没有任何已制裁或受限制的记录，所有账号与功能状态正常
          </div>
        </template>
        <template #columns>
          <a-table-column title="归属对象" :width="210">
            <template #cell="{ record }">
              <div class="obj-primary">
                <span>{{ record.accountname || '--' }}</span>
                <a-tag v-if="record.online" color="green" size="small">在线</a-tag>
              </div>
              <div class="obj-sub">
                <span v-if="record.mId">UID {{ record.mId }}</span>
                <span v-if="record.characName"> · 角色 {{ record.characName }}</span>
                <span v-if="record.ip"> · IP {{ record.ip }}</span>
              </div>
            </template>
          </a-table-column>
          <a-table-column title="制裁类型" :width="190">
            <template #cell="{ record }">
              <a-tag :color="tagColor(record)">{{ record.typeName }}</a-tag>
              <div class="obj-sub">{{ record.sourceTable }}</div>
            </template>
          </a-table-column>
          <a-table-column title="制裁详情与原因">
            <template #cell="{ record }">
              <div class="obj-primary">{{ record.detail || '--' }}</div>
              <div class="obj-sub">
                {{ record.reason ? `原因：${record.reason}` : '无备注' }}
                {{ record.adminId ? ` · 操作人：${record.adminId}` : '' }}
              </div>
            </template>
          </a-table-column>
          <a-table-column title="起止时间" :width="180">
            <template #cell="{ record }">
              <div class="obj-sub">起：{{ record.startTime }}</div>
              <div class="obj-sub">止：{{ record.endTime }}</div>
            </template>
          </a-table-column>
          <a-table-column title="操作" :width="185" align="center">
            <template #cell="{ record }">
              <a-space>
                <a-button size="small" status="success" :loading="acting" @click="releaseSingle(record)">
                  解除此项
                </a-button>
                <a-button
                  v-if="record.mId"
                  size="small"
                  type="outline"
                  status="success"
                  :loading="acting"
                  @click="releaseAccount(record)"
                >
                  全解账号
                </a-button>
              </a-space>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </a-card>

    <a-modal
      v-model:visible="applyOpen"
      title="对账号发起制裁"
      :width="480"
      :ok-loading="acting"
      ok-text="执行制裁"
      @ok="submitApply"
      @cancel="applyOpen = false"
    >
      <a-form :model="applyForm" layout="vertical" size="small">
        <a-form-item label="账号 UID">
          <a-input-number v-model="applyForm.mId" :min="1" placeholder="输入 d_taiwan.accounts.UID（也可从账号/角色页快捷进入）" style="width: 100%;" />
        </a-form-item>
        <a-form-item label="制裁类型">
          <a-select v-model="applyForm.punishType">
            <a-option
              v-for="opt in presets"
              :key="opt.punishType"
              :value="opt.punishType"
              :label="`${opt.name} (type=${opt.punishType})`"
            />
          </a-select>
          <div v-if="selectedPresetDesc" style="margin-top: 6px; font-size: 12px; color: #2563eb;">
            {{ selectedPresetDesc }}
          </div>
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="14">
            <a-form-item label="持续时间（小时）">
              <a-input-number v-model="applyForm.durationHours" :disabled="applyForm.permanent" :min="1" :max="87600" style="width: 100%;" />
            </a-form-item>
          </a-col>
          <a-col :span="10">
            <a-form-item label="永久制裁">
              <a-switch v-model="applyForm.permanent" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-form-item label="若在线踢下线">
          <a-switch v-model="applyForm.kickIfOnline" />
        </a-form-item>
        <a-form-item label="原因说明">
          <a-input v-model="applyForm.reason" :max-length="100" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.sanctions-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.kpi-card {
  background: #ffffff;
  border: 1px solid #e6ebf2;
  border-radius: 12px;
  padding: 14px 16px;
  box-shadow: 0 2px 10px rgba(15, 23, 42, 0.03);
}

.kpi-label {
  font-size: 12px;
  color: #64748b;
}

.kpi-value {
  font-size: 24px;
  font-weight: 700;
  color: #0f172a;
  margin-top: 4px;
}

.kpi-warn .kpi-value { color: #d97706; }
.kpi-danger .kpi-value { color: #dc2626; }
.kpi-info .kpi-value { color: #2563eb; }

.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.switch-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #475569;
}

.obj-primary {
  font-size: 13px;
  font-weight: 500;
  color: #1e293b;
  display: flex;
  align-items: center;
  gap: 6px;
}

.obj-sub {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}

@media (max-width: 960px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
