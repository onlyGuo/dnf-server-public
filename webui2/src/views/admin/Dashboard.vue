<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Request from '../../api/Request';
import { SanctionApi } from '../../api/sanction';
import bgImg from '../../assets/images/admin/dashboard/bg2.png';

const router = useRouter();
const userInfo = ref<any>(null);
const stats = ref({
  accountTotal: 0,
  characTotal: 0,
  sanctionTotal: 0,
  runningChannels: '--' as string | number,
});

const shortcuts = [
  {
    title: '账号管理',
    desc: '查看在线状态、点券充值及账号制裁/解封',
    path: '/admin/player/accounts',
    accent: '#2563eb',
    superOnly: false,
  },
  {
    title: '角色管理',
    desc: '等级/决斗、背包邮件、附加 Buff、自动清理任务与制裁',
    path: '/admin/player/roles',
    accent: '#7c3aed',
    superOnly: false,
  },
  {
    title: '制裁管理',
    desc: '排查限制交易（punish_type=11）、封号与反外挂日志，支持一键全解',
    path: '/admin/player/sanctions',
    accent: '#dc2626',
    superOnly: false,
  },
  {
    title: '频道管理',
    desc: '启停频道、查看内存占用并实时管理连接地址',
    path: '/admin/channels',
    accent: '#059669',
    superOnly: true,
  },
  {
    title: '服务器配置',
    desc: '读取并修改服务端最高等级限制（默认 70 级并自动重启生效）',
    path: '/admin/server/config',
    accent: '#4f46e5',
    superOnly: true,
  },
  {
    title: 'PVF 与图标',
    desc: '上传 Script.pvf、同步图标包与浏览道具数据',
    path: '/admin/pvf/manager',
    accent: '#d97706',
    superOnly: true,
  },
  {
    title: '登录器配置',
    desc: '管理公告图、登录器版本、密钥与客户端参数',
    path: '/admin/login/config',
    accent: '#0891b2',
    superOnly: true,
  },
];

onMounted(async () => {
  try {
    const sess = await Request.get<any>('api/v1/session');
    userInfo.value = sess.data;
  } catch {
    // keep going
  }
  const tasks: Promise<void>[] = [
    Request.get<any>('api/v1/account?page=1&pageSize=1').then((res) => {
      stats.value.accountTotal = Number(res.data?.totalSize ?? 0);
    }).catch(() => {}),
    Request.get<any>('api/v1/charac?page=1&pageSize=1').then((res) => {
      stats.value.characTotal = Number(res.data?.totalSize ?? 0);
    }).catch(() => {}),
    SanctionApi.list({ includeHackLogs: false }).then((res) => {
      stats.value.sanctionTotal = Number(res.data?.summary?.totalActive ?? 0);
    }).catch(() => {}),
  ];
  if (userInfo.value?.admin === 2) {
    tasks.push(
      Request.get<any>('/api/v1/admin/channels', { timeout: 10000 }).then((res) => {
        const list = res.data?.channels || [];
        stats.value.runningChannels = list.filter((c: any) => c.enabled && c.status === 'RUNNING').length;
      }).catch(() => {})
    );
  }
  await Promise.all(tasks);
});
</script>

<template>
  <div class="page-shell dashboard-shell">
    <div class="hero-banner" :style="{ backgroundImage: `linear-gradient(120deg, rgba(15, 23, 42, 0.88) 0%, rgba(30, 58, 138, 0.72) 100%), url(${bgImg})` }">
      <div class="hero-text">
        <div class="hero-eyebrow">DNF SERVER OPERATIONS CONSOLE</div>
        <h1>欢迎回来，{{ userInfo?.account || '管理员' }}</h1>
        <p>实时掌控游戏账号、角色状态、在线热修改组件、频道负载与风控制裁解除。</p>
      </div>
      <div class="hero-actions">
        <a-button type="primary" size="large" @click="router.push('/admin/player/roles')">
          进入角色管理
        </a-button>
        <a-button size="large" class="hero-ghost-btn" @click="router.push('/admin/player/sanctions')">
          制裁与解封中心
        </a-button>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card" @click="router.push('/admin/player/accounts')">
        <div class="stat-label">纳管账号总数</div>
        <div class="stat-value">{{ stats.accountTotal }}</div>
        <div class="stat-foot">点击前往账号管理</div>
      </div>
      <div class="stat-card" @click="router.push('/admin/player/roles')">
        <div class="stat-label">纳管角色总数</div>
        <div class="stat-value">{{ stats.characTotal }}</div>
        <div class="stat-foot">支持在线 Buff / 清任务 / 改等级</div>
      </div>
      <div class="stat-card" :class="stats.sanctionTotal > 0 ? 'stat-alert' : 'stat-ok'" @click="router.push('/admin/player/sanctions')">
        <div class="stat-label">活跃制裁 / 限制</div>
        <div class="stat-value">{{ stats.sanctionTotal }}</div>
        <div class="stat-foot">{{ stats.sanctionTotal > 0 ? '存在制裁记录，点击一键排查解除' : '全服当前无活跃制裁记录' }}</div>
      </div>
      <div class="stat-card" @click="userInfo?.admin === 2 && router.push('/admin/channels')">
        <div class="stat-label">运行中频道</div>
        <div class="stat-value">{{ stats.runningChannels }}</div>
        <div class="stat-foot">{{ userInfo?.admin === 2 ? '点击查看频道健康度与内存' : 'GM 工作台已就绪' }}</div>
      </div>
    </div>

    <div class="shortcut-grid">
      <div
        v-for="item in shortcuts.filter(s => !s.superOnly || userInfo?.admin === 2)"
        :key="item.path"
        class="shortcut-card"
        @click="router.push(item.path)"
      >
        <div class="shortcut-bar" :style="{ background: item.accent }"></div>
        <div class="shortcut-title">{{ item.title }}</div>
        <div class="shortcut-desc">{{ item.desc }}</div>
      </div>
    </div>
  </div>
</template>

<style scoped lang="less">
.dashboard-shell {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.hero-banner {
  border-radius: 16px;
  padding: 28px 30px;
  background-size: cover;
  background-position: center;
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.16);
}

.hero-eyebrow {
  font-size: 11px;
  letter-spacing: 0.14em;
  color: #93c5fd;
  font-weight: 700;
  margin-bottom: 6px;
}

.hero-text h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 700;
  color: #ffffff;
}

.hero-text p {
  margin: 8px 0 0;
  font-size: 13px;
  color: rgba(241, 245, 249, 0.85);
}

.hero-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.hero-ghost-btn {
  background: rgba(255, 255, 255, 0.14) !important;
  border: 1px solid rgba(255, 255, 255, 0.3) !important;
  color: #ffffff !important;
  &:hover {
    background: rgba(255, 255, 255, 0.24) !important;
  }
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.stat-card {
  background: #ffffff;
  border: 1px solid #e6ebf2;
  border-radius: 14px;
  padding: 18px 20px;
  cursor: pointer;
  transition: transform 0.18s, box-shadow 0.18s;
  box-shadow: 0 3px 12px rgba(15, 23, 42, 0.035);
  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 10px 24px rgba(37, 99, 235, 0.1);
  }
}

.stat-label {
  font-size: 12px;
  color: #64748b;
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #0f172a;
  margin-top: 6px;
}

.stat-foot {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 6px;
}

.stat-alert .stat-value {
  color: #dc2626;
}

.stat-ok .stat-value {
  color: #059669;
}

.shortcut-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.shortcut-card {
  background: #ffffff;
  border: 1px solid #e6ebf2;
  border-radius: 14px;
  padding: 18px 20px;
  cursor: pointer;
  position: relative;
  overflow: hidden;
  transition: transform 0.18s, box-shadow 0.18s, border-color 0.18s;
  box-shadow: 0 3px 12px rgba(15, 23, 42, 0.035);
  &:hover {
    transform: translateY(-2px);
    border-color: #bfdbfe;
    box-shadow: 0 10px 22px rgba(15, 23, 42, 0.07);
  }
}

.shortcut-bar {
  width: 34px;
  height: 4px;
  border-radius: 999px;
  margin-bottom: 12px;
}

.shortcut-title {
  font-size: 16px;
  font-weight: 600;
  color: #0f172a;
}

.shortcut-desc {
  margin-top: 6px;
  font-size: 13px;
  color: #64748b;
  line-height: 1.5;
}

@media (max-width: 960px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .shortcut-grid { grid-template-columns: 1fr; }
}
</style>
