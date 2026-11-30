<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createTicket, exportTickets, pageTickets } from '../api/tickets'
import { listCustomers } from '../api/customers'
import { listUsers } from '../api/users'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()

const STATUS = [
  { value: 'PENDING', label: '待受理' },
  { value: 'IN_PROGRESS', label: '处理中' },
  { value: 'RESOLVED', label: '待确认' },
  { value: 'CLOSED', label: '已关闭' },
  { value: 'CANCELLED', label: '已取消' }
]
const PRIORITY = [
  { value: 'LOW', label: '低' },
  { value: 'MEDIUM', label: '中' },
  { value: 'HIGH', label: '高' },
  { value: 'URGENT', label: '紧急' }
]
const CATEGORY = [
  { value: 'HARDWARE', label: '硬件' },
  { value: 'SOFTWARE', label: '软件' },
  { value: 'NETWORK', label: '网络' },
  { value: 'ACCOUNT', label: '账号' },
  { value: 'OTHER', label: '其他' }
]

const statusMeta = Object.fromEntries(STATUS.map((s) => [s.value, s]))
const priorityMeta = Object.fromEntries(PRIORITY.map((p) => [p.value, p]))
const categoryMeta = Object.fromEntries(CATEGORY.map((c) => [c.value, c]))

const statusTagType = {
  PENDING: 'info',
  IN_PROGRESS: 'primary',
  RESOLVED: 'warning',
  CLOSED: 'success',
  CANCELLED: 'danger'
}
const priorityTagType = { LOW: 'info', MEDIUM: '', HIGH: 'warning', URGENT: 'danger' }

const filters = reactive({
  keyword: '',
  status: '',
  priority: '',
  category: '',
  customerId: null,
  assigneeId: null,
  dateRange: []
})
const pagination = reactive({ current: 1, size: 10, total: 0 })
const rows = ref([])
const loading = ref(false)
const customers = ref([])
const staff = ref([])

const createVisible = ref(false)
const creating = ref(false)
const createFormRef = ref()
const createForm = reactive({
  title: '',
  description: '',
  priority: 'MEDIUM',
  category: 'SOFTWARE',
  customerId: null
})
const createRules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  description: [{ required: true, message: '请描述问题', trigger: 'blur' }],
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }]
}

const buildParams = () => {
  const params = {
    page: pagination.current,
    size: pagination.size
  }
  if (filters.keyword) params.keyword = filters.keyword
  if (filters.status) params.status = filters.status
  if (filters.priority) params.priority = filters.priority
  if (filters.category) params.category = filters.category
  if (filters.customerId) params.customerId = filters.customerId
  if (filters.assigneeId) params.assigneeId = filters.assigneeId
  if (filters.dateRange?.length === 2) {
    params.createdFrom = filters.dateRange[0]
    params.createdTo = filters.dateRange[1]
  }
  return params
}

const load = async () => {
  loading.value = true
  try {
    const data = await pageTickets(buildParams())
    rows.value = data.records
    pagination.total = data.total
  } finally {
    loading.value = false
  }
}

const search = () => {
  pagination.current = 1
  load()
}

const reset = () => {
  Object.assign(filters, { keyword: '', status: '', priority: '', category: '', customerId: null, assigneeId: null, dateRange: [] })
  search()
}

const openCreate = () => {
  Object.assign(createForm, { title: '', description: '', priority: 'MEDIUM', category: 'SOFTWARE', customerId: null })
  createVisible.value = true
}

const submitCreate = async () => {
  await createFormRef.value.validate()
  creating.value = true
  try {
    const detail = await createTicket({
      title: createForm.title,
      description: createForm.description,
      priority: createForm.priority,
      category: createForm.category,
      customerId: createForm.customerId
    })
    ElMessage.success(`已提交 ${detail.summary.ticketNo}`)
    createVisible.value = false
    router.push({ name: 'ticket-detail', params: { id: detail.summary.id } })
  } finally {
    creating.value = false
  }
}

const download = async () => {
  const response = await exportTickets(buildParams())
  const url = URL.createObjectURL(new Blob([response.data]))
  const link = document.createElement('a')
  link.href = url
  link.download = `工单导出-${new Date().toISOString().slice(0, 10)}.xlsx`
  link.click()
  URL.revokeObjectURL(url)
}

const openDetail = (row) => router.push({ name: 'ticket-detail', params: { id: row.id } })

onMounted(async () => {
  await load()
  customers.value = await listCustomers({ enabled: true })
  if (auth.isStaff) {
    staff.value = await listUsers({ enabled: true })
  }
})
</script>

<template>
  <div class="page">
    <div class="toolbar">
      <el-input v-model="filters.keyword" placeholder="标题 / 单号 / 描述" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="filters.status" placeholder="状态" clearable style="width: 120px">
        <el-option v-for="item in STATUS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="filters.priority" placeholder="优先级" clearable style="width: 110px">
        <el-option v-for="item in PRIORITY" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="filters.category" placeholder="分类" clearable style="width: 110px">
        <el-option v-for="item in CATEGORY" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="filters.customerId" placeholder="客户" clearable filterable style="width: 160px">
        <el-option v-for="item in customers" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-select v-if="auth.isStaff" v-model="filters.assigneeId" placeholder="处理人" clearable filterable style="width: 140px">
        <el-option v-for="item in staff" :key="item.id" :label="item.displayName" :value="item.id" />
      </el-select>
      <el-date-picker
        v-model="filters.dateRange"
        type="datetimerange"
        value-format="YYYY-MM-DDTHH:mm:ss"
        start-placeholder="创建起"
        end-placeholder="创建止"
        style="width: 320px"
      />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button @click="download">导出 Excel</el-button>
      <el-button type="primary" @click="openCreate">新建工单</el-button>
    </div>

    <div class="card">
      <el-table v-loading="loading" :data="rows" stripe @row-click="openDetail" style="cursor: pointer">
        <el-table-column prop="ticketNo" label="单号" width="180" class-name="nowrap" />
        <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType[row.status]" effect="light">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="优先级" width="90">
          <template #default="{ row }">
            <el-tag :type="priorityTagType[row.priority]" effect="plain">{{ row.priorityLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="categoryLabel" label="分类" width="90" />
        <el-table-column prop="customerName" label="客户" width="150" show-overflow-tooltip />
        <el-table-column prop="requesterName" label="报单人" width="100" />
        <el-table-column prop="assigneeName" label="处理人" width="100">
          <template #default="{ row }">{{ row.assigneeName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170">
          <template #default="{ row }">{{ row.createdAt?.replace('T', ' ').slice(0, 16) }}</template>
        </el-table-column>
      </el-table>

      <div class="table-footer">
        <el-pagination
          v-model:current-page="pagination.current"
          v-model:page-size="pagination.size"
          :total="pagination.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </div>

    <el-dialog v-model="createVisible" title="新建工单" width="560px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-position="top">
        <el-form-item label="标题" prop="title">
          <el-input v-model="createForm.title" maxlength="120" show-word-limit />
        </el-form-item>
        <el-form-item label="问题描述" prop="description">
          <el-input v-model="createForm.description" type="textarea" :rows="4" maxlength="4000" show-word-limit />
        </el-form-item>
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="createForm.customerId" filterable placeholder="选择客户" style="width: 100%">
            <el-option v-for="item in customers" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="优先级">
              <el-select v-model="createForm.priority" style="width: 100%">
                <el-option v-for="item in PRIORITY" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="createForm.category" style="width: 100%">
                <el-option v-for="item in CATEGORY" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>
