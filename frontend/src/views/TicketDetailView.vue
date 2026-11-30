<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assignTicket, commentTicket, getTicket, transitionTicket } from '../api/tickets'
import { listUsers } from '../api/users'
import { useAuthStore } from '../stores/auth'
import { useNarrow } from '../composables/useNarrow'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
// 桌面三列、手机一列；这是 el-descriptions 的列数参数，CSS 改不了
const narrow = useNarrow()

const detail = ref(null)
const loading = ref(false)
const staff = ref([])
const commentText = ref('')
const submitting = ref(false)

const dialog = reactive({
  visible: false,
  target: '',
  title: '',
  needNote: false,
  needResolution: false,
  note: '',
  resolution: ''
})

const summary = computed(() => detail.value?.summary)

const statusTagType = {
  PENDING: 'info',
  IN_PROGRESS: 'primary',
  RESOLVED: 'warning',
  CLOSED: 'success',
  CANCELLED: 'danger'
}

const statusText = {
  PENDING: '待受理',
  IN_PROGRESS: '处理中',
  RESOLVED: '待确认',
  CLOSED: '已关闭',
  CANCELLED: '已取消'
}

const load = async () => {
  loading.value = true
  try {
    detail.value = await getTicket(route.params.id)
  } finally {
    loading.value = false
  }
}

const labelFor = (target) => {
  const status = summary.value?.status
  if (target === 'IN_PROGRESS' && status === 'PENDING') return '受理'
  if (target === 'IN_PROGRESS' && status === 'RESOLVED') return '驳回'
  if (target === 'IN_PROGRESS' && status === 'CLOSED') return '重开'
  if (target === 'RESOLVED') return '提交处理结论'
  if (target === 'CLOSED') return '验收通过'
  if (target === 'CANCELLED') return '取消工单'
  return target
}

const openDialog = (target) => {
  dialog.target = target
  dialog.title = labelFor(target)
  dialog.needResolution = target === 'RESOLVED'
  dialog.needNote = target === 'IN_PROGRESS' && summary.value.status === 'RESOLVED'
  dialog.note = ''
  dialog.resolution = ''
  dialog.visible = true
}

const handleAction = async (target) => {
  if (target === 'CLOSED') {
    await ElMessageBox.confirm('确认验收通过并关闭工单？', '确认', { type: 'warning' })
    await transitionTicket(route.params.id, { targetStatus: 'CLOSED' })
    ElMessage.success('工单已关闭')
    await load()
    return
  }
  if (target === 'IN_PROGRESS' && summary.value.status === 'PENDING') {
    if (auth.isAdmin) {
      dialog.target = 'ASSIGN'
      dialog.title = '指派处理人'
      dialog.needNote = false
      dialog.needResolution = false
      dialog.note = ''
      dialog.assigneeId = null
      if (!staff.value.length) staff.value = await listUsers({ enabled: true })
      dialog.visible = true
    } else {
      await assignTicket(route.params.id, {})
      ElMessage.success('已受理')
      await load()
    }
    return
  }
  openDialog(target)
}

const submitDialog = async () => {
  submitting.value = true
  try {
    if (dialog.target === 'ASSIGN') {
      if (!dialog.assigneeId) {
        ElMessage.warning('请选择处理人')
        return
      }
      await assignTicket(route.params.id, { assigneeId: dialog.assigneeId, note: dialog.note })
    } else {
      await transitionTicket(route.params.id, {
        targetStatus: dialog.target,
        resolution: dialog.resolution || undefined,
        note: dialog.note || undefined
      })
    }
    ElMessage.success('操作成功')
    dialog.visible = false
    await load()
  } finally {
    submitting.value = false
  }
}

const addComment = async () => {
  if (!commentText.value.trim()) return
  await commentTicket(route.params.id, { note: commentText.value.trim() })
  commentText.value = ''
  ElMessage.success('已添加评论')
  await load()
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page">
    <div class="toolbar">
      <el-button text @click="router.back()">← 返回</el-button>
      <div class="spacer"></div>
      <span class="muted" v-if="summary">{{ summary.ticketNo }}</span>
    </div>

    <template v-if="summary">
      <div class="card">
        <div class="head">
          <h2>{{ summary.title }}</h2>
          <div class="tags">
            <el-tag :type="statusTagType[summary.status]">{{ summary.statusLabel }}</el-tag>
            <el-tag effect="plain">{{ summary.priorityLabel }}</el-tag>
            <el-tag effect="plain" type="info">{{ summary.categoryLabel }}</el-tag>
          </div>
        </div>

        <el-descriptions :column="narrow ? 1 : 3" border size="small" style="margin-top: 14px">
          <el-descriptions-item label="客户">{{ summary.customerName }}</el-descriptions-item>
          <el-descriptions-item label="报单人">{{ summary.requesterName }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ summary.assigneeName || '未指派' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ summary.createdAt?.replace('T', ' ').slice(0, 16) }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{ summary.updatedAt?.replace('T', ' ').slice(0, 16) }}</el-descriptions-item>
          <el-descriptions-item label="版本">v{{ detail.version }}</el-descriptions-item>
        </el-descriptions>

        <div class="block">
          <div class="block-title">问题描述</div>
          <div class="text">{{ detail.description }}</div>
        </div>

        <div v-if="detail.resolution" class="block">
          <div class="block-title">处理结论</div>
          <div class="text">{{ detail.resolution }}</div>
        </div>

        <div class="detail-actions">
          <el-button
            v-for="action in detail.allowedActions"
            :key="action"
            :type="action === 'CANCELLED' ? 'danger' : 'primary'"
            @click="handleAction(action)"
          >
            {{ labelFor(action) }}
          </el-button>
          <span v-if="!detail.allowedActions.length" class="muted">当前状态没有可执行的动作</span>
        </div>
      </div>

      <div class="card" style="margin-top: 16px">
        <div class="block-title">处理记录</div>
        <el-timeline style="padding-left: 4px; margin-top: 12px">
          <el-timeline-item
            v-for="activity in detail.activities"
            :key="activity.id"
            :timestamp="activity.createdAt?.replace('T', ' ').slice(0, 16)"
            placement="top"
          >
            <div class="activity">
              <strong>{{ activity.typeLabel }}</strong>
              <span v-if="activity.fromStatus && activity.toStatus && activity.fromStatus !== activity.toStatus" class="muted">
                {{ statusText[activity.fromStatus] || activity.fromStatus }} → {{ statusText[activity.toStatus] || activity.toStatus }}
              </span>
              <span class="muted">· {{ activity.operatorName }}</span>
            </div>
            <div v-if="activity.note" class="note">{{ activity.note }}</div>
          </el-timeline-item>
        </el-timeline>

        <el-input v-model="commentText" type="textarea" :rows="2" maxlength="1000" placeholder="补充说明…" />
        <div style="text-align: right; margin-top: 8px">
          <el-button size="small" @click="addComment">添加评论</el-button>
        </div>
      </div>
    </template>

    <el-dialog v-model="dialog.visible" :title="dialog.title" width="520px">
      <el-form label-position="top">
        <el-form-item v-if="dialog.target === 'ASSIGN'" label="处理人">
          <el-select v-model="dialog.assigneeId" filterable placeholder="选择处理人" style="width: 100%">
            <el-option
              v-for="item in staff"
              :key="item.id"
              :label="`${item.displayName}（${item.roleLabel}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-if="dialog.needResolution" label="处理结论" required>
          <el-input v-model="dialog.resolution" type="textarea" :rows="4" maxlength="2000" show-word-limit />
        </el-form-item>
        <el-form-item :label="dialog.needNote ? '驳回原因' : '说明'" :required="dialog.needNote">
          <el-input v-model="dialog.note" type="textarea" :rows="3" maxlength="1000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitDialog">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: flex-start;
  flex-wrap: wrap;
}

h2 {
  margin: 0;
  font-size: 1.25rem;
}

.tags {
  display: flex;
  gap: 8px;
}

.block {
  margin-top: 18px;
}

.block-title {
  font-weight: 600;
  color: #334155;
  margin-bottom: 8px;
}

.text {
  white-space: pre-wrap;
  line-height: 1.7;
  color: #475569;
}

.activity {
  display: flex;
  gap: 8px;
  align-items: baseline;
}

.note {
  margin-top: 4px;
  color: #64748b;
  white-space: pre-wrap;
}

@media (max-width: 768px) {
  h2 {
    font-size: 1.3rem;
    line-height: 1.35;
  }

  .head {
    flex-direction: column;
    gap: 10px;
  }

  .tags {
    flex-wrap: wrap;
  }

  .block {
    margin-top: 20px;
  }

  .block-title {
    font-size: 1rem;
  }

  /* 手机上动作用整行按钮，指哪打哪，不用瞄准 */
  .detail-actions {
    display: grid;
    grid-template-columns: 1fr;
    gap: 10px;
    margin-top: 20px;
  }

  .detail-actions .el-button {
    width: 100%;
    margin: 0;
    min-height: 44px;
  }

  .activity {
    flex-wrap: wrap;
    gap: 4px 8px;
  }
}
</style>
