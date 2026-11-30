<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createCustomer, listCustomers, updateCustomer } from '../api/customers'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const rows = ref([])
const loading = ref(false)
const keyword = ref('')

const dialog = reactive({ visible: false, editing: null })
const formRef = ref()
const form = reactive({ name: '', contactName: '', contactPhone: '', remark: '', enabled: true })
const rules = {
  name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }]
}

const load = async () => {
  loading.value = true
  try {
    rows.value = await listCustomers({ keyword: keyword.value || undefined })
  } finally {
    loading.value = false
  }
}

const open = (row) => {
  dialog.editing = row || null
  Object.assign(form, row
    ? { name: row.name, contactName: row.contactName, contactPhone: row.contactPhone, remark: row.remark, enabled: row.enabled }
    : { name: '', contactName: '', contactPhone: '', remark: '', enabled: true })
  dialog.visible = true
}

const submit = async () => {
  await formRef.value.validate()
  if (dialog.editing) {
    await updateCustomer(dialog.editing.id, { ...form })
    ElMessage.success('已更新')
  } else {
    await createCustomer({ ...form })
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
      <div class="filter-row">
        <el-input v-model="keyword" placeholder="客户名称 / 联系人" clearable @keyup.enter="load" />
        <el-button type="primary" @click="load">查询</el-button>
      </div>
      <el-button v-if="auth.isAdmin" class="create-btn" type="primary" @click="open(null)">新建客户</el-button>
    </div>

    <div class="card">
      <div class="only-desktop">
        <el-table v-loading="loading" :data="rows" stripe>
          <el-table-column prop="id" label="#" width="70" />
          <el-table-column prop="name" label="客户名称" min-width="180" />
          <el-table-column prop="contactName" label="联系人" width="130" />
          <el-table-column prop="contactPhone" label="联系电话" width="160" />
          <el-table-column prop="remark" label="备注" min-width="200" show-overflow-tooltip />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain">{{ row.enabled ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90" v-if="auth.isAdmin">
            <template #default="{ row }">
              <el-button link type="primary" @click="open(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-loading="loading" class="only-mobile entity-list">
        <button
          v-for="row in rows"
          :key="row.id"
          type="button"
          class="entity-card"
          :disabled="!auth.isAdmin"
          @click="open(row)"
        >
          <span class="entity-head">
            <span>{{ row.name }}</span>
            <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain" size="small">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </span>
          <span class="entity-meta">{{ row.contactName || '未填联系人' }} · {{ row.contactPhone || '未填电话' }}</span>
          <span v-if="row.remark" class="entity-note">{{ row.remark }}</span>
        </button>
        <p v-if="!loading && !rows.length" class="muted" style="text-align: center; margin: 24px 0">还没有客户</p>
      </div>
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑客户' : '新建客户'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="客户名称" prop="name">
          <el-input v-model="form.name" maxlength="64" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="form.contactName" maxlength="32" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="form.contactPhone" maxlength="20" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
        <el-form-item label="启用">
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
.filter-row {
  display: flex;
  gap: 10px;
  min-width: 0;
}

.filter-row .el-input {
  width: 240px;
}

@media (max-width: 768px) {
  .toolbar {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .filter-row .el-input {
    width: auto;
    flex: 1;
  }

  .filter-row .el-button {
    flex: 0 0 auto;
  }

  .create-btn {
    width: 100%;
    margin: 0;
  }
}
</style>
