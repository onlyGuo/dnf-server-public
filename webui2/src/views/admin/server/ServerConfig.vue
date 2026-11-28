<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import {
  getServerConfig,
  type ServerConfigState,
  updateServerMaxLevel
} from '../../../api/serverConfig'

const PRESET_LEVELS = [
  { level: 50, tag: '经典' },
  { level: 60, tag: '60版' },
  { level: 65, tag: '' },
  { level: 70, tag: '默认' },
  { level: 75, tag: '' },
  { level: 80, tag: '' },
  { level: 85, tag: '经典' },
  { level: 86, tag: '安徒恩' },
  { level: 88, tag: '' },
  { level: 90, tag: '卢克' },
  { level: 95, tag: '泰波尔斯' },
  { level: 99, tag: '极限' }
]

const loading = ref(false)
const saving = ref(false)
const config = ref<ServerConfigState | null>(null)
const form = reactive({
  maxLevel: 70,
  restartChannels: true
})

const shortHash = (hash?: string | null) => {
  if (!hash) return '--'
  return `${hash.slice(0, 12)}...${hash.slice(-8)}`
}

const syncBadge = computed(() => {
  if (!config.value) return { text: '检测中', color: 'gray' }
  if (!config.value.binaryAvailable) return { text: '未检测到二进制', color: 'orange' }
  return config.value.inSync
    ? { text: '已与二进制同步', color: 'green' }
    : { text: '与二进制不一致', color: 'red' }
})

const hasUnsavedChange = computed(() => {
  if (!config.value) return false
  return form.maxLevel !== config.value.binaryMaxLevel || form.maxLevel !== config.value.maxLevel
})

async function loadConfig() {
  loading.value = true
  try {
    const data = await getServerConfig()
    config.value = data
    form.maxLevel = data.binaryMaxLevel ?? data.maxLevel ?? 70
  } finally {
    loading.value = false
  }
}

async function applyLevel(targetLevel: number) {
  if (!Number.isInteger(targetLevel) || targetLevel < 1 || targetLevel > 127) {
    Message.warning('最高等级必须在 1 ～ 127 之间')
    return
  }
  saving.value = true
  try {
    const data = await updateServerMaxLevel(targetLevel, form.restartChannels)
    config.value = data
    form.maxLevel = data.maxLevel
    const restarted = data.restart?.restarted?.length || 0
    const failed = data.restart?.failed?.length || 0
    if (failed > 0) {
      Message.warning(`最高等级已修改为 ${data.maxLevel} 级，${restarted} 个频道重启成功，${failed} 个失败`)
    } else if (form.restartChannels && restarted > 0) {
      Message.success(`最高等级已设为 ${data.maxLevel} 级，已重启 ${restarted} 个频道并生效`)
    } else {
      Message.success(`最高等级已设为 ${data.maxLevel} 级（共写入 df_game_r）`)
    }
  } finally {
    saving.value = false
  }
}

function handleSave() {
  return applyLevel(Number(form.maxLevel))
}

function handleResetDefault() {
  form.maxLevel = config.value?.defaultMaxLevel ?? 70
  return applyLevel(form.maxLevel)
}

onMounted(() => {
  loadConfig().catch(() => {})
})
</script>

<template>
  <div class="server-config-page page-shell">
    <div class="page-hero">
      <div>
        <h1 class="page-title">服务器配置</h1>
        <p class="page-subtitle">
          直接读取并同步修改服务端核心参数。最高等级从 <code>df_game_r</code> 二进制提取，默认为 70 级并自动生效。
        </p>
      </div>
      <div class="hero-actions">
        <a-button @click="loadConfig" :loading="loading">
          <template #icon><icon-refresh /></template>
          刷新二进制检测
        </a-button>
        <a-button
          v-if="!config || config.maxLevel !== (config.defaultMaxLevel || 70) || config.binaryMaxLevel !== (config.defaultMaxLevel || 70)"
          type="outline"
          status="warning"
          :loading="saving"
          @click="handleResetDefault"
        >
          恢复默认 70 级
        </a-button>
      </div>
    </div>

    <a-spin :loading="loading" style="width: 100%; display: block">
      <div class="summary-grid">
        <div class="stat-card">
          <div class="stat-label">当前配置上限</div>
          <div class="stat-value">
            {{ config?.maxLevel ?? 70 }} <span class="stat-unit">级</span>
          </div>
          <div class="stat-foot">
            系统默认 {{ config?.defaultMaxLevel ?? 70 }} 级 · 更新于 {{ config?.updatedAt || '尚未记录' }}
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-label">二进制实时检测（df_game_r）</div>
          <div class="stat-value-row">
            <span class="stat-value">
              {{ config?.binaryMaxLevel != null ? `${config.binaryMaxLevel} 级` : '--' }}
            </span>
            <a-tag :color="syncBadge.color">{{ syncBadge.text }}</a-tag>
          </div>
          <div class="stat-foot" :title="config?.binarySha256 || ''">
            SHA-256: <code>{{ shortHash(config?.binarySha256) }}</code>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-label">持久化与运行时目录</div>
          <div class="path-list">
            <div class="path-row">
              <span class="path-badge">运行时</span>
              <code>{{ config?.binaryPath || '/home/neople/game/df_game_r' }}</code>
            </div>
            <div class="path-row">
              <span class="path-badge">持久化</span>
              <code>{{ config?.dataBinaryPath || '/data/df_game_r' }}</code>
              <a-tag v-if="config?.dataBinaryAvailable" size="small" color="arcoblue">
                {{ config.dataBinaryMaxLevel }} 级
              </a-tag>
            </div>
          </div>
        </div>
      </div>

      <a-card class="config-card" :bordered="false">
        <template #title>
          <div class="card-title-row">
            <span class="card-title-text">最高等级限制</span>
            <a-tag color="arcoblue" size="small">df_game_r 二进制直写</a-tag>
          </div>
        </template>

        <div class="config-body">
          <div class="field-block">
            <div class="field-label">快捷等级预设</div>
            <div class="preset-grid">
              <button
                v-for="item in PRESET_LEVELS"
                :key="item.level"
                type="button"
                class="preset-chip"
                :class="{ active: form.maxLevel === item.level }"
                @click="form.maxLevel = item.level"
              >
                <span class="preset-num">{{ item.level }} 级</span>
                <span v-if="item.tag" class="preset-tag">{{ item.tag }}</span>
              </button>
            </div>
          </div>

          <div class="field-row">
            <div class="field-block inline-input">
              <div class="field-label">自定义最高等级（1 ~ 127 级）</div>
              <a-input-number
                v-model="form.maxLevel"
                :min="config?.minLevel ?? 1"
                :max="config?.maxSupportedLevel ?? 127"
                :precision="0"
                style="width: 190px"
                size="large"
              >
                <template #suffix>级</template>
              </a-input-number>
            </div>

            <div class="field-block switch-block">
              <div class="field-label">生效方式</div>
              <div class="switch-row">
                <a-switch v-model="form.restartChannels" />
                <span class="switch-hint">保存后自动重启运行中的游戏频道使其立即生效</span>
              </div>
            </div>
          </div>

          <a-alert v-if="config && !config.binaryAvailable" type="warning" show-icon>
            {{ config.binaryError || '未在当前环境中找到 df_game_r 可执行文件，仅当部署在游戏服务端环境时才可直接写入生效。' }}
          </a-alert>

          <a-alert v-else type="info" show-icon>
            修改将同步校验并更新 <code>df_game_r</code> 中的 15 处等级上限、SP 成长校验及经验拦截指令，同时自动同步持久化目录与在线通知校验哈希；请确保所选等级对应的 <code>Script.pvf</code> 经验表完整。
          </a-alert>

          <div class="action-bar">
            <a-button
              type="primary"
              size="large"
              :loading="saving"
              :disabled="!config?.binaryAvailable && !config?.dataBinaryAvailable"
              @click="handleSave"
            >
              <template #icon><icon-check /></template>
              {{ hasUnsavedChange ? `应用最高等级（${form.maxLevel} 级）` : `重新应用当前等级（${form.maxLevel} 级）` }}
            </a-button>
            <span v-if="hasUnsavedChange" class="pending-note">
              待生效变更：{{ config?.binaryMaxLevel ?? '--' }} 级 → {{ form.maxLevel }} 级
            </span>
          </div>
        </div>
      </a-card>
    </a-spin>
  </div>
</template>

<style scoped lang="less">
.server-config-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero-actions {
  display: flex;
  gap: 10px;
  align-items: center;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
}

.stat-card {
  background: #ffffff;
  border: 1px solid #e6ebf2;
  border-radius: 12px;
  padding: 16px 18px;
  box-shadow: 0 3px 12px rgba(15, 23, 42, 0.035);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stat-label {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  letter-spacing: 0.02em;
}

.stat-value-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.stat-value {
  font-size: 26px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.2;
}

.stat-unit {
  font-size: 14px;
  font-weight: 500;
  color: #64748b;
}

.stat-foot {
  font-size: 12px;
  color: #64748b;
}

.path-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.path-row {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #334155;
  flex-wrap: wrap;

  code {
    background: #f8fafc;
    border: 1px solid #e2e8f0;
    padding: 1px 6px;
    border-radius: 5px;
    font-size: 11.5px;
  }
}

.path-badge {
  font-size: 11px;
  font-weight: 600;
  color: #1d4ed8;
  background: #eff6ff;
  padding: 1px 6px;
  border-radius: 4px;
}

.config-card {
  padding: 4px 6px;
}

.card-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.card-title-text {
  font-size: 16px;
  font-weight: 700;
  color: #0f172a;
}

.config-body {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.field-block {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.field-label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.preset-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.preset-chip {
  appearance: none;
  border: 1px solid #dbe3ef;
  background: #f8fafc;
  color: #1e293b;
  border-radius: 10px;
  padding: 8px 14px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  transition: all 0.16s ease;

  &:hover {
    border-color: #93c5fd;
    background: #eff6ff;
    color: #1d4ed8;
  }

  &.active {
    border-color: #2563eb;
    background: #2563eb;
    color: #ffffff;
    box-shadow: 0 4px 12px rgba(37, 99, 235, 0.24);

    .preset-tag {
      background: rgba(255, 255, 255, 0.22);
      color: #ffffff;
    }
  }
}

.preset-tag {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
  background: #e2e8f0;
  color: #475569;
}

.field-row {
  display: flex;
  gap: 32px;
  align-items: flex-end;
  flex-wrap: wrap;
}

.switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 36px;
}

.switch-hint {
  font-size: 13px;
  color: #475569;
}

.action-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.pending-note {
  font-size: 13px;
  font-weight: 600;
  color: #d97706;
}

@media (max-width: 960px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }
}
</style>
