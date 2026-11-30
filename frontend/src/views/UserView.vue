<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createUser, listUsers, updateUser } from '../api/users'

const rows = ref([])
const loading = ref(false)

const dialog = reactive({ visible: false, editing: null })
const formRef = ref()
const form = reactive({ username: '', password: '', displayName: '', role: 'AGENT', enabled: true })
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  displayName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  password: [{ min: 8, message: '密码至少 8 位', trigger: 'blur' }]
}

const roleLabel = { EMPLOYEE: '报单人', AGENT: '处理人', ADMIN: '管理员' }

const load = async () => {
  loading.value = true
  try {
    rows.value = await listUsers({})
  } finally {
    loading.value = false
  }
}

const open = (row) => {
  dialog.editing = row || null
  Object.assign(form, row
    ? { username: row.username, password: '', displayName: row.displayName, role: row.role, enabled: row.enabled }
    : { username: '', password: '', displayName: '', role: 'AGENT', enabled: true })
  dialog.visible = true
}

const submit = async () => {
  await formRef.value.validate()
  if (dialog.editing) {
    await updateUser(dialog.editing.id, {
      displayName: form.displayName,
      role: form.role,
      enabled: form.enabled,
      password: form.password || undefined
    })
    ElMessage.success('已更新')
  } else {
    await createUser({ username: form.username, password: form.password, displayName: form.displayName, role: form.role })
    ElMessage.success('已创建')
  }
  dialog.visible = false
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="toolbar">
      <div class="spacer"></div>
      <el-button type="primary" @click="open(null)">新建用户</el-button>
    </div>

    <div class="card">
      <div class="only-desktop">
        <el-table v-loading="loading" :data="rows" stripe>
          <el-table-column prop="id" label="#" width="70" />
          <el-table-column prop="username" label="用户名" width="160" />
          <el-table-column prop="displayName" label="姓名" width="140" />
          <el-table-column label="角色" width="110">
            <template #default="{ row }">
              <el-tag effect="plain">{{ roleLabel[row.role] || row.role }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain">{{ row.enabled ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button link type="primary" @click="open(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-loading="loading" class="only-mobile entity-list">
        <button v-for="row in rows" :key="row.id" type="button" class="entity-card" @click="open(row)">
          <span class="entity-head">
            <span>{{ row.displayName }}</span>
            <el-tag effect="plain" size="small">{{ roleLabel[row.role] || row.role }}</el-tag>
          </span>
          <span class="entity-meta">
            {{ row.username }} · {{ row.enabled ? '启用' : '停用' }}
          </span>
        </button>
        <p v-if="!loading && !rows.length" class="muted" style="text-align: center; margin: 24px 0">还没有用户</p>
      </div>
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑用户' : '新建用户'" width="460px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="Boolean(dialog.editing)" maxlength="32" />
        </el-form-item>
        <el-form-item label="姓名" prop="displayName">
          <el-input v-model="form.displayName" maxlength="32" />
        </el-form-item>
        <el-form-item :label="dialog.editing ? '重置密码（留空不改）' : '密码'" prop="password">
          <el-input v-model="form.password" type="password" show-password maxlength="64" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width: 100%">
            <el-option label="报单人" value="EMPLOYEE" />
            <el-option label="处理人" value="AGENT" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="dialog.editing" label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
@media (max-width: 768px) {
  .toolbar {
    display: block;
  }

  .toolbar .el-button {
    width: 100%;
    margin: 0;
  }
}
</style>
