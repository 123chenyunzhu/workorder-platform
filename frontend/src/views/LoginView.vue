<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const demoAccounts = [
  { label: '管理员', username: 'admin', password: 'Admin@123' },
  { label: '处理人', username: 'agent1', password: 'Agent@123' },
  { label: '报单人', username: 'employee1', password: 'Emp@123' }
]

const fill = (account) => {
  form.username = account.username
  form.password = account.password
}

const submit = async () => {
  await formRef.value.validate()
  loading.value = true
  try {
    await auth.login({ username: form.username, password: form.password })
    ElMessage.success('登录成功')
    router.replace(route.query.redirect || '/tickets')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-head">
        <div class="logo">WO</div>
        <div>
          <h1>工单平台</h1>
          <p class="muted">Internal Service Desk</p>
        </div>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" size="large" placeholder="admin" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="••••••••"
            autocomplete="current-password"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <div class="demo">
        <div class="muted" style="margin-bottom: 8px">演示账号（点击填入）</div>
        <el-space wrap>
          <el-button v-for="account in demoAccounts" :key="account.username" size="small" plain @click="fill(account)">
            {{ account.label }} {{ account.username }}
          </el-button>
        </el-space>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: radial-gradient(circle at 20% 20%, #1e3a8a 0%, #0f172a 55%, #020617 100%);
  padding: 24px;
}

.login-card {
  width: 400px;
  max-width: 100%;
  background: #fff;
  border-radius: 16px;
  padding: 32px;
  box-shadow: 0 24px 60px rgba(2, 6, 23, 0.45);
}

.login-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 24px;
}

.logo {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: #2563eb;
  color: #fff;
  display: grid;
  place-items: center;
  font-weight: 700;
}

h1 {
  font-size: 1.3rem;
  margin: 0;
}

.muted {
  margin: 2px 0 0;
  color: #8a94a6;
  font-size: 0.85rem;
}

.demo {
  margin-top: 24px;
  border-top: 1px dashed #e2e8f0;
  padding-top: 16px;
}

@media (max-width: 768px) {
  .login-page {
    padding: 16px;
    align-items: center;
  }

  .login-card {
    width: 100%;
    min-width: 0;
    padding: 24px 20px;
    border-radius: 14px;
  }

  .demo :deep(.el-space) {
    width: 100%;
    row-gap: 8px;
  }

  .demo :deep(.el-space__item) {
    margin-bottom: 4px;
  }
}
</style>
