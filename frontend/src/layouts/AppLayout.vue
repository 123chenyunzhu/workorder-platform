<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const activeMenu = computed(() => {
  if (route.path.startsWith('/tickets')) return '/tickets'
  return route.path
})

// 页头只留当前位置：右上角已经有姓名与角色，左侧再放一遍人名是重复信息
const sectionTitle = computed(() => {
  if (route.path.startsWith('/tickets')) {
    return route.name === 'ticket-detail' ? '工单详情' : '工单'
  }
  if (route.path.startsWith('/customers')) return '客户'
  if (route.path.startsWith('/users')) return '用户'
  return '工单平台'
})

const logout = async () => {
  await ElMessageBox.confirm('确定退出登录？', '提示', { type: 'warning' })
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <el-container style="height: 100vh">
    <el-aside width="208px" class="aside only-desktop">
      <div class="brand">
        <span class="brand-mark">WO</span>
        <div>
          <div class="brand-name">工单平台</div>
          <div class="brand-sub">Service Desk</div>
        </div>
      </div>
      <el-menu :default-active="activeMenu" router class="menu">
        <el-menu-item index="/tickets">
          <el-icon><Tickets /></el-icon>
          <span>工单</span>
        </el-menu-item>
        <el-menu-item index="/customers">
          <el-icon><OfficeBuilding /></el-icon>
          <span>客户</span>
        </el-menu-item>
        <el-menu-item v-if="auth.isAdmin" index="/users">
          <el-icon><User /></el-icon>
          <span>用户</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="pagetip">{{ sectionTitle }}</div>
        <el-dropdown>
          <span class="user-chip">
            {{ auth.user?.displayName }}
            <el-tag size="small" effect="plain" style="margin-left: 8px">{{ auth.user?.roleLabel }}</el-tag>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main style="padding: 0">
        <router-view />
      </el-main>
    </el-container>

    <!-- 手机上侧边栏横不过去，改成拇指够得到的底部标签栏 -->
    <nav class="tabbar only-mobile" aria-label="主导航">
      <router-link class="tab" :class="{ 'is-active': activeMenu === '/tickets' }" to="/tickets">
        <el-icon><Tickets /></el-icon>
        <span>工单</span>
      </router-link>
      <router-link class="tab" :class="{ 'is-active': activeMenu === '/customers' }" to="/customers">
        <el-icon><OfficeBuilding /></el-icon>
        <span>客户</span>
      </router-link>
      <router-link v-if="auth.isAdmin" class="tab" :class="{ 'is-active': activeMenu === '/users' }" to="/users">
        <el-icon><User /></el-icon>
        <span>用户</span>
      </router-link>
    </nav>
  </el-container>
</template>

<style scoped>
.aside {
  background: #101828;
  color: #fff;
  display: flex;
  flex-direction: column;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand-mark {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  background: #3b82f6;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 0.95rem;
}

.brand-name {
  font-weight: 600;
  font-size: 1rem;
}

.brand-sub {
  font-size: 0.72rem;
  color: rgba(255, 255, 255, 0.55);
}

.menu {
  border-right: none;
  background: transparent;
  padding: 8px;
}

.menu :deep(.el-menu-item) {
  color: rgba(255, 255, 255, 0.72);
  border-radius: 8px;
  margin-bottom: 4px;
}

.menu :deep(.el-menu-item.is-active) {
  background: rgba(59, 130, 246, 0.18);
  color: #fff;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #e5e9f0;
  height: 58px;
}

.pagetip {
  font-weight: 600;
  color: #334155;
}

.user-chip {
  display: flex;
  align-items: center;
  cursor: pointer;
  color: #334155;
}

.tabbar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 20;
  display: flex;
  background: #fff;
  border-top: 1px solid #e5e9f0;
  padding-bottom: env(safe-area-inset-bottom);
}

.tab {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 56px;
  font-size: 0.78rem;
  color: #64748b;
  text-decoration: none;
  -webkit-tap-highlight-color: transparent;
}

.tab .el-icon {
  font-size: 20px;
}

.tab.is-active {
  color: #2563eb;
  font-weight: 600;
}

.tab.is-active .el-icon {
  transform: translateY(-1px);
}

@media (max-width: 768px) {
  .header {
    height: 54px;
    padding: 0 14px;
  }

  .pagetip {
    font-size: 1.05rem;
  }

  .user-chip {
    font-size: 0.9rem;
  }
}

/* 极窄屏把角色标签收起来，优先保证姓名与标题不被挤断 */
@media (max-width: 420px) {
  .user-chip :deep(.el-tag) {
    display: none;
  }
}
</style>
