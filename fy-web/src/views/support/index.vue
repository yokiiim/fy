<script setup>
import { ref, onMounted, onUnmounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { createTicket, getMyTickets, getTicketDetail, replyTicket, rateTicket } from '../../api/ticket'
import { openSse } from '../../utils/sse'

const categories = [
  { value: 'REFUND', label: '退款/支付' },
  { value: 'INVOICE', label: '发票' },
  { value: 'EXAM', label: '考试/证书' },
  { value: 'ACCOUNT', label: '账号/安全' },
  { value: 'PROMISE', label: '承诺/赔付' },
  { value: 'PRICE', label: '价格/活动' },
  { value: 'ORDER', label: '订单/售后' },
  { value: 'LEGAL', label: '投诉/合规' },
  { value: 'SCOPE', label: '超范围咨询' },
  { value: 'SYSTEM', label: '系统异常' },
  { value: 'OTHER', label: '其他' },
]

function categoryText(value) {
  return categories.find(item => item.value === value)?.label || value || '-'
}

const statusText = { 1: '待处理', 2: '处理中', 3: '待你补充', 4: '已解决', 5: '已关闭' }
const statusTag = { 1: 'danger', 2: 'warning', 3: 'info', 4: 'success', 5: 'info' }

const form = ref({ question: '', category: 'OTHER' })
const submitting = ref(false)
const loading = ref(false)
const tickets = ref([])

const dialogVisible = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const replyContent = ref('')
const sending = ref(false)
const ratingScore = ref(0)
const rating = ref(false)

const canReply = computed(() => detail.value && [1, 2, 3, 4].includes(detail.value.ticket.status))

async function load() {
  loading.value = true
  try {
    tickets.value = (await getMyTickets()) || []
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!form.value.question.trim()) {
    ElMessage.warning('请先描述遇到的问题')
    return
  }
  submitting.value = true
  try {
    const ticket = await createTicket({ ...form.value, question: form.value.question.trim() })
    ElMessage.success(`工单已提交：${ticket.ticketNo}`)
    form.value = { question: '', category: 'OTHER' }
    await load()
    await open(ticket.id)
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function open(id) {
  dialogVisible.value = true
  detailLoading.value = true
  replyContent.value = ''
  ratingScore.value = 0
  try {
    detail.value = await getTicketDetail(id)
  } catch (e) {
    dialogVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function submitRate() {
  if (!ratingScore.value) {
    ElMessage.warning('请先选择星级')
    return
  }
  rating.value = true
  try {
    await rateTicket(detail.value.ticket.id, ratingScore.value)
    ElMessage.success('感谢你的评价')
    detail.value = await getTicketDetail(detail.value.ticket.id)
    await load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    rating.value = false
  }
}

async function send() {
  if (!replyContent.value.trim()) return
  sending.value = true
  try {
    await replyTicket(detail.value.ticket.id, replyContent.value.trim())
    replyContent.value = ''
    detail.value = await getTicketDetail(detail.value.ticket.id)
    await load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    sending.value = false
  }
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

let sse = null
let refreshTimer = null

/**
 * 客服回复/状态变更后自动刷新列表；详情弹窗打开且是同一工单时同步刷新
 */
function scheduleRefresh(event) {
  if (refreshTimer) clearTimeout(refreshTimer)
  refreshTimer = setTimeout(async () => {
    await load()
    if (detail.value && dialogVisible.value && event?.ticketId === detail.value.ticket.id) {
      try {
        detail.value = await getTicketDetail(detail.value.ticket.id)
      } catch (e) {
        // 拦截器已提示
      }
    }
  }, 400)
}

onMounted(() => {
  load()
  sse = openSse('/api/tickets/stream', {
    onEvent: ({ event, data }) => {
      if (event === 'ticket' && data?.ticketId) {
        scheduleRefresh(data)
      }
    },
  })
})

onUnmounted(() => {
  if (sse) sse.close()
  if (refreshTimer) clearTimeout(refreshTimer)
})
</script>

<template>
  <div class="support">
    <el-card shadow="never" class="block">
      <template #header>
        <div class="card-title">
          <span>提交问题</span>
          <span class="tip">退款、发票等问题建议先咨询智能客服，仍未解决再提交工单</span>
        </div>
      </template>
      <el-form :model="form" label-width="80px">
        <el-form-item label="问题分类">
          <el-select v-model="form.category" style="width: 220px">
            <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input
            v-model="form.question"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请描述具体问题，涉及订单请附订单号"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="submit">提交工单</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="block">
      <template #header>
        <div class="card-title">
          <span>我的工单</span>
          <el-button text @click="load">刷新</el-button>
        </div>
      </template>
      <el-table v-loading="loading" :data="tickets" @row-click="row => open(row.id)">
        <el-table-column prop="ticketNo" label="工单号" width="200" />
        <el-table-column prop="title" label="问题" show-overflow-tooltip />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTag[row.status]" size="small">{{ statusText[row.status] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="180">
          <template #default="{ row }">{{ formatTime(row.lastMessageAt || row.createTime) }}</template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && tickets.length === 0" description="还没有工单" />
    </el-card>

    <el-dialog v-model="dialogVisible" title="工单详情" width="640px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="工单号">{{ detail.ticket.ticketNo }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusTag[detail.ticket.status]" size="small">
                {{ statusText[detail.ticket.status] }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="分类">{{ categoryText(detail.ticket.category) }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatTime(detail.ticket.createTime) }}</el-descriptions-item>
          </el-descriptions>

          <div class="messages">
            <div
              v-for="msg in detail.messages"
              :key="msg.id"
              class="message"
              :class="{ mine: msg.senderType === 1, system: msg.senderType === 3 }"
            >
              <div class="bubble">
                <div class="meta">
                  {{ msg.senderType === 1 ? '我' : msg.senderType === 2 ? '客服' : '系统' }}
                  · {{ formatTime(msg.createTime) }}
                </div>
                <div class="content">{{ msg.content }}</div>
              </div>
            </div>
          </div>

          <div v-if="canReply" class="reply">
            <el-input v-model="replyContent" type="textarea" :rows="2" placeholder="补充说明..." />
            <el-button type="primary" :loading="sending" @click="send">发送</el-button>
          </div>
          <el-alert v-else type="info" :closable="false" title="工单已关闭，如需继续咨询请重新提交" />

          <div v-if="[4, 5].includes(detail.ticket.status)" class="rate">
            <span class="rate-label">服务评价</span>
            <template v-if="detail.ticket.satisfaction">
              <el-rate :model-value="detail.ticket.satisfaction" disabled show-score />
            </template>
            <template v-else>
              <el-rate v-model="ratingScore" />
              <el-button size="small" type="primary" :loading="rating" @click="submitRate">
                提交评价
              </el-button>
            </template>
          </div>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.support {
  padding: 16px;
}
.block {
  margin-bottom: 16px;
}
.card-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.tip {
  color: #909399;
  font-size: 12px;
}
.messages {
  margin: 16px 0;
  max-height: 320px;
  overflow-y: auto;
}
.message {
  display: flex;
  margin-bottom: 10px;
}
.message.mine {
  justify-content: flex-end;
}
.bubble {
  max-width: 78%;
  background: #f4f4f5;
  border-radius: 6px;
  padding: 8px 10px;
}
.message.mine .bubble {
  background: #ecf5ff;
}
.message.system .bubble {
  background: #fafafa;
  color: #909399;
}
.meta {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}
.content {
  white-space: pre-wrap;
  line-height: 1.6;
}
.reply {
  display: flex;
  gap: 8px;
  align-items: flex-end;
}
.rate {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding-top: 10px;
  border-top: 1px dashed #ebeef5;
}
.rate-label {
  font-size: 13px;
  color: #606266;
}
</style>
