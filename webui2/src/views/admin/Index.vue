<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from "vue";
import RuoyiIcon from "../../components/RuoyiIcon.vue";
import router from "../../router";
import { ApiGlobalConfig } from "../../api/ApiGlobalConfig.ts";
import Request from "../../api/Request.ts";

interface NavItem {
  path: string;
  title: string;
  icon: string;
  superOnly?: boolean;
}

interface NavSection {
  id: string;
  title: string;
  superOnly?: boolean;
  items: NavItem[];
}

const navSections: NavSection[] = [
  {
    id: 'overview',
    title: '总览',
    items: [
      { path: '/dashboard', title: '首页概览', icon: 'dashboard' }
    ]
  },
  {
    id: 'player',
    title: '玩家与安全',
    items: [
      { path: '/player/accounts', title: '账号管理', icon: 'user' },
      { path: '/player/roles', title: '角色管理', icon: 'role' },
      { path: '/player/sanctions', title: '制裁管理', icon: 'shield' }
    ]
  },
  {
    id: 'server',
    title: '服务端运维',
    superOnly: true,
    items: [
      { path: '/channels', title: '频道管理', icon: 'desktop' },
      { path: '/server/config', title: '服务器配置', icon: 'sliders' },
      { path: '/pvf/manager', title: 'PVF 与图标', icon: 'apps' },
      { path: '/database', title: '数据库管理', icon: 'database' }
    ]
  },
  {
    id: 'client',
    title: '客户端与分发',
    superOnly: true,
    items: [
      { path: '/login/config', title: '登录器配置', icon: 'settings' },
      { path: '/login/versions', title: '版本管理', icon: 'post' },
      { path: '/login/keys', title: '密钥管理', icon: 'key' },
      { path: '/assist', title: '客户端管理', icon: 'component' }
    ]
  }
];

const collapsed = ref(false);
const onCollapse = () => {
  collapsed.value = !collapsed.value;
};

const userInfo = ref<any>(null);
const selectedKey = ref<string>('/dashboard');
const breadcrumbList = ref<string[]>(['管理平台', '首页概览']);
const historyPages = ref<Array<{ path: string; meta: { title: string; icon: string } }>>([
  { path: '/dashboard', meta: { title: '首页概览', icon: 'dashboard' } }
]);

const isSuperAdmin = computed(() => userInfo.value?.admin === 2);

const visibleSections = computed(() => {
  return navSections.filter(sec => !sec.superOnly || isSuperAdmin.value);
});

const canViewRoute = computed(() => {
  if (!userInfo.value) return false;
  if (userInfo.value.admin === 2) return true;
  const path = router.currentRoute.value.path;
  return path === '/admin/dashboard' || path.startsWith('/admin/player/');
});

const findNavItem = (path: string): { section: NavSection; item: NavItem } | null => {
  for (const section of visibleSections.value) {
    const found = section.items.find(item => item.path === path);
    if (found) {
      return { section, item: found };
    }
  }
  return null;
};

const navigateTo = (rawPath: string) => {
  const normalized = rawPath.startsWith('/') ? rawPath : `/${rawPath}`;
  const found = findNavItem(normalized);
  if (!found) {
    if (normalized !== '/dashboard') {
      navigateTo('/dashboard');
    }
    return;
  }

  selectedKey.value = found.item.path;
  breadcrumbList.value =
    found.section.items.length === 1 && found.section.id === 'overview'
      ? ['管理平台', found.item.title]
      : ['管理平台', found.section.title, found.item.title];

  const exists = historyPages.value.find(page => page.path === found.item.path);
  if (!exists) {
    historyPages.value.push({
      path: found.item.path,
      meta: { title: found.item.title, icon: found.item.icon }
    });
  }

  const fullPath = `/admin${found.item.path}`;
  if (router.currentRoute.value.fullPath !== fullPath) {
    router.push({ path: fullPath });
  }
};

onMounted(async () => {
  try {
    const response = await Request.get('api/v1/session');
    userInfo.value = response.data;
  } catch {
    return;
  }
  nextTick(() => {
    let path = router.currentRoute.value.path;
    if (!path || path.trim() === '/') {
      path = window.location.pathname;
    }
    const menuPath = path.startsWith('/admin') ? (path.slice(6) || '/dashboard') : '/dashboard';
    if (findNavItem(menuPath)) {
      navigateTo(menuPath);
    } else {
      navigateTo('/dashboard');
    }
  });
});

const imgBaseUrl = ApiGlobalConfig.imageViewer.baseURL;

const onDeleteTab = (tabKey: string | number) => {
  const key = String(tabKey);
  const index = historyPages.value.findIndex(page => page.path === key);
  if (index !== -1) {
    historyPages.value.splice(index, 1);
    if (key === selectedKey.value) {
      const lastPage = historyPages.value[historyPages.value.length - 1];
      if (lastPage) {
        navigateTo(lastPage.path);
      }
    }
  }
};

const logout = () => {
  localStorage.removeItem('token');
  router.replace('/login');
};
</script>

<template>
  <div class="admin-page">
    <a-layout class="admin-layout">
      <aside class="app-sider" :class="{ collapsed }">
        <div class="sider-brand" @click="navigateTo('/dashboard')">
          <div class="brand-emblem">
            <img src="../../assets/images/icon.png" alt="Logo" />
          </div>
          <div v-if="!collapsed" class="brand-copy">
            <div class="brand-title">DNF 管理平台</div>
            <div class="brand-sub">Server Console</div>
          </div>
        </div>

        <nav class="sider-nav" aria-label="主导航">
          <div v-for="section in visibleSections" :key="section.id" class="nav-section">
            <div v-if="!collapsed" class="section-label">{{ section.title }}</div>
            <div v-else class="section-divider" />

            <div class="section-items">
              <template v-for="item in section.items" :key="item.path">
                <a-tooltip
                  v-if="collapsed"
                  :content="item.title"
                  position="right"
                >
                  <button
                    type="button"
                    class="nav-item is-collapsed"
                    :class="{ active: selectedKey === item.path }"
                    @click="navigateTo(item.path)"
                  >
                    <span class="nav-icon">
                      <ruoyi-icon :icon-name="item.icon" />
                    </span>
                  </button>
                </a-tooltip>
                <button
                  v-else
                  type="button"
                  class="nav-item"
                  :class="{ active: selectedKey === item.path }"
                  @click="navigateTo(item.path)"
                >
                  <span class="active-indicator" />
                  <span class="nav-icon">
                    <ruoyi-icon :icon-name="item.icon" />
                  </span>
                  <span class="nav-label">{{ item.title }}</span>
                </button>
              </template>
            </div>
          </div>
        </nav>

        <div class="sider-footer">
          <div v-if="!collapsed && userInfo" class="role-pill">
            <span class="status-dot" />
            <span>{{ isSuperAdmin ? '超级管理员' : 'GM 管理员' }}</span>
          </div>
          <button
            type="button"
            class="collapse-trigger"
            :title="collapsed ? '展开侧边栏' : '收起侧边栏'"
            @click="onCollapse"
          >
            <icon-menu-unfold v-if="collapsed" />
            <icon-menu-fold v-else />
            <span v-if="!collapsed">收起导航</span>
          </button>
        </div>
      </aside>

      <a-layout class="layout-right">
        <a-layout-header class="layout-header">
          <div class="toggle-button" @click="onCollapse">
            <icon-menu-unfold v-if="collapsed" />
            <icon-menu-fold v-else />
          </div>
          <div class="breadcrumb-container">
            <a-breadcrumb :style="{ margin: '16px 0' }">
              <a-breadcrumb-item v-for="(item, idx) in breadcrumbList" :key="idx">{{ item }}</a-breadcrumb-item>
            </a-breadcrumb>
          </div>
          <div class="right">
            <a-dropdown trigger="hover">
              <div class="right-user-info">
                <div class="user-info-left">
                  <a-avatar v-if="userInfo && userInfo.avatar" :size="34">
                    <img alt="avatar" :src="imgBaseUrl + '/' + userInfo.avatar" />
                  </a-avatar>
                  <a-avatar v-else-if="userInfo" :size="34" :style="{ backgroundColor: '#2563eb' }">
                    {{ userInfo.account }}
                  </a-avatar>
                  <a-avatar v-else :size="34" :style="{ backgroundColor: '#2563eb' }">
                    <icon-user />
                  </a-avatar>
                </div>
                <div class="user-info-right">
                  <div class="user-name">{{ userInfo?.account || '管理员' }}</div>
                  <div class="user-role" v-if="userInfo">{{ userInfo.admin === 2 ? '超级管理员' : 'GM' }}</div>
                </div>
              </div>
              <template #content>
                <a-doption>
                  <icon-user style="margin-right: 10px" />个人信息
                </a-doption>
                <a-doption>
                  <icon-lock style="margin-right: 10px" />修改密码
                </a-doption>
                <a-doption @click="logout">
                  <icon-poweroff style="margin-right: 10px" />退出登录
                </a-doption>
              </template>
            </a-dropdown>
          </div>
        </a-layout-header>

        <a-layout-content class="layout-content">
          <a-tabs
            class="layout-tabs"
            hide-content
            closable
            editable
            @delete="onDeleteTab"
            v-model:active-key="selectedKey"
            @change="(key: string | number) => navigateTo(String(key))"
          >
            <a-tab-pane
              v-for="page in historyPages"
              :key="page.path"
              :title="page.meta.title"
              :closable="page.path !== selectedKey && historyPages.length > 1"
            />
          </a-tabs>
          <div class="content-view">
            <a-scrollbar style="height: 100%; overflow: auto;">
              <router-view v-if="canViewRoute" :key="router.currentRoute.value.fullPath" class="router-viewer" />
            </a-scrollbar>
          </div>
        </a-layout-content>
      </a-layout>
    </a-layout>
  </div>
</template>

<style scoped lang="less">
.admin-page {
  height: 100vh;
  background: #f3f6fb;

  .admin-layout {
    height: 100%;
    display: flex;
    flex-direction: row;
  }
}

.app-sider {
  width: 232px;
  min-width: 232px;
  height: 100%;
  background: #ffffff;
  border-right: 1px solid #e6ebf2;
  display: flex;
  flex-direction: column;
  user-select: none;
  transition: width 0.2s cubic-bezier(0.22, 1, 0.36, 1), min-width 0.2s cubic-bezier(0.22, 1, 0.36, 1);
  z-index: 20;

  &.collapsed {
    width: 68px;
    min-width: 68px;
  }
}

.sider-brand {
  height: 58px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  gap: 11px;
  border-bottom: 1px solid #eef2f7;
  cursor: pointer;
  flex-shrink: 0;

  .collapsed & {
    justify-content: center;
    padding: 0;
  }
}

.brand-emblem {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  background: linear-gradient(135deg, #eff6ff 0%, #dbeafe 100%);
  border: 1px solid #bfdbfe;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.12);

  img {
    width: 22px;
    height: 22px;
    border-radius: 6px;
  }
}

.brand-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.brand-title {
  font-size: 14.5px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.25;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.brand-sub {
  font-size: 11px;
  font-weight: 500;
  color: #94a3b8;
  letter-spacing: 0.03em;
  line-height: 1.2;
}

.sider-nav {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 12px 10px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.nav-section {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.section-label {
  padding: 2px 10px 4px;
  font-size: 11px;
  font-weight: 600;
  color: #94a3b8;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.section-divider {
  width: 24px;
  height: 1px;
  background: #e8edf5;
  margin: 2px auto 4px;
}

.section-items {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.nav-item {
  position: relative;
  appearance: none;
  border: 1px solid transparent;
  background: transparent;
  width: 100%;
  height: 38px;
  padding: 0 12px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  color: #475569;
  font-size: 13.5px;
  font-weight: 500;
  text-align: left;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;

  &:hover {
    background: #f8fafc;
    color: #0f172a;
  }

  &.active {
    background: linear-gradient(90deg, #eff6ff 0%, #f5f9ff 100%);
    border-color: rgba(37, 99, 235, 0.15);
    color: #1d4ed8;
    font-weight: 600;

    .nav-icon {
      color: #2563eb;
    }

    .active-indicator {
      opacity: 1;
      transform: scaleY(1);
    }
  }

  &.is-collapsed {
    width: 42px;
    height: 40px;
    padding: 0;
    margin: 0 auto;
    justify-content: center;
  }
}

.active-indicator {
  position: absolute;
  left: 0;
  top: 9px;
  bottom: 9px;
  width: 3px;
  border-radius: 0 3px 3px 0;
  background: #2563eb;
  opacity: 0;
  transform: scaleY(0.4);
  transition: opacity 0.16s ease, transform 0.16s ease;
}

.nav-icon {
  width: 18px;
  height: 18px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  flex-shrink: 0;
  color: #64748b;
}

.nav-label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sider-footer {
  padding: 10px;
  border-top: 1px solid #eef2f7;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex-shrink: 0;
}

.role-pill {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 6px 10px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  font-size: 12px;
  font-weight: 500;
  color: #475569;
}

.status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}

.collapse-trigger {
  appearance: none;
  border: 1px solid #e6ebf2;
  background: #ffffff;
  color: #475569;
  height: 34px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s ease;

  &:hover {
    color: #2563eb;
    border-color: #bfdbfe;
    background: #eff6ff;
  }
}

.layout-right {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #f3f6fb;

  .layout-header {
    background: #ffffff;
    border-bottom: 1px solid #e6ebf2;
    padding: 0 20px;
    display: flex;
    align-items: center;
    height: 58px;
    box-shadow: 0 1px 4px rgba(15, 23, 42, 0.025);

    .toggle-button {
      font-size: 18px;
      cursor: pointer;
      color: #475569;
      padding: 6px 8px;
      border-radius: 8px;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      transition: all 0.2s;

      &:hover {
        color: #2563eb;
        background: #eff6ff;
      }
    }

    .breadcrumb-container {
      flex: 1;
      margin-left: 14px;
      display: flex;
      justify-content: left;

      :deep(.arco-breadcrumb-item) {
        color: #64748b !important;
        font-size: 13px;

        &:last-child {
          color: #0f172a !important;
          font-weight: 600;
        }
      }
    }

    .right {
      display: flex;
      align-items: center;

      .right-user-info {
        display: flex;
        align-items: center;
        cursor: pointer;
        padding: 4px 12px 4px 6px;
        border-radius: 999px;
        border: 1px solid #e6ebf2;
        background: #f8fafc;
        transition: all 0.2s;

        &:hover {
          background: #eff6ff;
          border-color: #bfdbfe;
        }

        .user-info-left {
          display: flex;
          align-items: center;
          justify-content: center;
        }

        .user-info-right {
          display: flex;
          flex-direction: column;
          justify-content: center;
          margin-left: 8px;
          line-height: 1.25;

          .user-name {
            color: #0f172a;
            font-size: 13px;
            font-weight: 600;
          }

          .user-role {
            color: #64748b;
            font-size: 11px;
          }
        }
      }
    }
  }

  .layout-content {
    display: flex;
    flex-direction: column;
    flex: 1;
    overflow: hidden;

    .layout-tabs {
      background: #ffffff;
      border-bottom: 1px solid #e8edf5;
      padding: 4px 16px 0;

      :deep(.arco-tabs-content) {
        padding-top: 0 !important;
      }
    }

    .content-view {
      flex: 1;
      overflow: auto;
      background: #f3f6fb;

      :deep(.arco-scrollbar) {
        height: 100%;
        overflow: auto;
      }
    }
  }
}
</style>
