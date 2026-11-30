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

const logout = async () => {
  await ElMessageBox.confirm('确定退出登录？', '提示', { type: 'warning' })
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <el-container style="height: 100vh">
    <el-aside width="208px" class="aside">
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
        <div class="pagetip">{{ auth.user?.displayName || '未登录' }}</div>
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
</style>
