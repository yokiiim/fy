<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getAgentTickets,
  getAgentTicketDetail,
  claimTicket,
  agentReply,
  transferTicket,
  resolveTicket,
  closeTicket,
  getServiceStats,
  getPolicies,
  getQuickReplies,
  getAgentOptions,
} from '../../api/ticket'
import { openSse } from '../../utils/sse'

const statusText = { 1: '待处理', 2: '处理中', 3: '待用户补充', 4: '已解决', 5: '已关闭' }
const statusTag = { 1: 'danger', 2: 'warning', 3: 'info', 4: 'success', 5: 'info' }
const priorityText = { 1: '低', 2: '中', 3: '高' }
const categories = [
  { value: '', label: '全部分类' },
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

const stats = ref({})
const filters = ref({ status: null, category: '', mine: false })
const loading = ref(false)
const tickets = ref([])
const detail = ref(null)
const detailLoading = ref(false)
const replyContent = ref('')
const quickReplyId = ref(null)
const sending = ref(false)
const quickReplies = ref([])
const policyVisible = ref(false)
const policyKeyword = ref('')
const policies = ref([])
const transferVisible = ref(false)
const transferTarget = ref(null)
const transferReason = ref('')
const transferring = ref(false)
const agentOptions = ref([])

let sse = null
let refreshTimer = null

/**
 * SSE 收到工单事件后合并刷新：400ms 内的多次事件只触发一次请求
 */
function scheduleRefresh(event) {
  if (refreshTimer) clearTimeout(refreshTimer)
  refreshTimer = setTimeout(async () => {
    await refresh()
    if (detail.value && event?.ticketId === detail.value.ticket.id) {
      try {
        detail.value = await getAgentTicketDetail(detail.value.ticket.id)
      } catch (e) {
        // 拦截器已提示
      }
    }
  }, 400)
}

async function loadStats() {
  try {
    stats.value = (await getServiceStats()) || {}
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadTickets() {
  loading.value = true
  try {
    const params = { mine: filters.value.mine }
    if (filters.value.status) params.status = filters.value.status
    if (filters.value.category) params.category = filters.value.category
    tickets.value = (await getAgentTickets(params)) || []
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

async function refresh() {
  await Promise.all([loadStats(), loadTickets()])
}

async function select(row) {
  detailLoading.value = true
  replyContent.value = ''
  quickReplyId.value = null
  try {
    detail.value = await getAgentTicketDetail(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function reloadDetail() {
  if (!detail.value) return
  detail.value = await getAgentTicketDetail(detail.value.ticket.id)
  await refresh()
}

async function claim() {
  try {
    await claimTicket(detail.value.ticket.id)
    ElMessage.success('认领成功')
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  }
}

async function reply() {
  if (!replyContent.value.trim()) {
    ElMessage.warning('回复内容不能为空')
    return
  }
  sending.value = true
  try {
    await agentReply(detail.value.ticket.id, replyContent.value.trim(), quickReplyId.value)
    replyContent.value = ''
    quickReplyId.value = null
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    sending.value = false
  }
}

async function resolve() {
  try {
    const { value } = await ElMessageBox.prompt('处理结论（可选）', '标记已解决', {
      inputPlaceholder: '例如：已退款 / 已重新开票',
      inputValue: '',
    })
    await resolveTicket(detail.value.ticket.id, value)
    ElMessage.success('已标记解决')
    await reloadDetail()
  } catch (e) {
    // 取消或拦截器提示
  }
}

async function close() {
  try {
    await ElMessageBox.confirm('关闭后用户需要重新建单，确认关闭？', '关闭工单', { type: 'warning' })
    await closeTicket(detail.value.ticket.id)
    ElMessage.success('已关闭')
    await reloadDetail()
  } catch (e) {
    // 取消或拦截器提示
  }
}

async function transfer() {
  if (!detail.value) return
  transferTarget.value = null
  transferReason.value = ''
  transferVisible.value = true
  try {
    agentOptions.value = (await getAgentOptions()) || []
  } catch (e) {
    // 拦截器已提示
  }
}

async function confirmTransfer() {
  if (!transferTarget.value) {
    ElMessage.warning('请选择要转派的客服')
    return
  }
  transferring.value = true
  try {
    await transferTicket(detail.value.ticket.id, transferTarget.value, transferReason.value.trim() || '转派')
    ElMessage.success('已转派')
    transferVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 取消或拦截器提示
  } finally {
    transferring.value = false
  }
}

function applyQuickReply(item) {
  replyContent.value = item.content
  quickReplyId.value = item.id
}

async function searchPolicies() {
  policies.value = (await getPolicies(policyKeyword.value)) || []
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

onMounted(async () => {
  await refresh()
  quickReplies.value = (await getQuickReplies()) || []
  await searchPolicies()
  sse = openSse('/api/service/tickets/stream', {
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
  <div class="workbench">
    <div class="stats">
      <el-card shadow="never"><div class="stat"><span>待处理</span><b class="danger">{{ stats.pending ?? 0 }}</b></div></el-card>
      <el-card shadow="never"><div class="stat"><span>我的处理中</span><b>{{ stats.mineProcessing ?? 0 }}</b></div></el-card>
      <el-card shadow="never"><div class="stat"><span>今日新增</span><b>{{ stats.createdToday ?? 0 }}</b></div></el-card>
      <el-card shadow="never"><div class="stat"><span>今日解决</span><b class="success">{{ stats.resolvedToday ?? 0 }}</b></div></el-card>
      <el-card shadow="never"><div class="stat"><span>平均首响</span><b>{{ stats.avgFirstReplySeconds ?? 0 }}s</b></div></el-card>
    </div>

    <div class="toolbar">
      <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 140px" @change="loadTickets">
        <el-option v-for="(label, value) in statusText" :key="value" :label="label" :value="Number(value)" />
      </el-select>
      <el-select v-model="filters.category" style="width: 140px" @change="loadTickets">
        <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-checkbox v-model="filters.mine" @change="loadTickets">只看我的</el-checkbox>
      <el-button type="primary" @click="refresh">刷新</el-button>
      <el-button @click="policyVisible = true">平台规则</el-button>
    </div>

    <el-row :gutter="16">
      <el-col :span="11">
        <el-card shadow="never" class="list-card">
          <el-table v-loading="loading" :data="tickets" height="620" highlight-current-row @row-click="select">
            <el-table-column prop="ticketNo" label="工单号" width="180" />
            <el-table-column prop="title" label="问题" show-overflow-tooltip />
            <el-table-column label="优先级" width="80">
              <template #default="{ row }">
                <el-tag v-if="row.priority === 3" type="danger" size="small">高</el-tag>
                <span v-else>{{ priorityText[row.priority] }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="statusTag[row.status]" size="small">{{ statusText[row.status] }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="受理人" width="90">
              <template #default="{ row }">{{ row.assigneeId || '未认领' }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <el-col :span="13">
        <el-card v-loading="detailLoading" shadow="never" class="detail-card">
          <template v-if="detail">
            <div class="detail-header">
              <div>
                <div class="ticket-no">{{ detail.ticket.ticketNo }}</div>
                <div class="sub">
                  用户 {{ detail.ticket.userId }} · {{ categoryText(detail.ticket.category) }} ·
                  创建 {{ formatTime(detail.ticket.createTime) }}
                  <span v-if="detail.ticket.satisfaction"> · 满意度 {{ detail.ticket.satisfaction }} 星</span>
                </div>
              </div>
              <div>
                <el-button v-if="!detail.ticket.assigneeId" type="primary" size="small" @click="claim">认领</el-button>
                <el-button v-else size="small" @click="transfer">转派</el-button>
                <el-button size="small" @click="resolve">解决</el-button>
                <el-button size="small" type="danger" plain @click="close">关闭</el-button>
              </div>
            </div>

            <el-tabs>
              <el-tab-pane label="对话">
                <div class="messages">
                  <div v-for="msg in detail.messages" :key="msg.id" class="message" :class="{ agent: msg.senderType === 2 }">
                    <div class="bubble">
                      <div class="meta">
                        {{ msg.senderType === 1 ? '用户' : msg.senderType === 2 ? '客服' : '系统' }}
                        · {{ formatTime(msg.createTime) }}
                      </div>
                      <div class="content">{{ msg.content }}</div>
                    </div>
                  </div>
                </div>
                <el-select
                  placeholder="选择快捷话术"
                  clearable
                  style="width: 100%; margin-bottom: 8px"
                  @change="id => applyQuickReply(quickReplies.find(q => q.id === id))"
                >
                  <el-option v-for="item in quickReplies" :key="item.id" :label="item.title" :value="item.id" />
                </el-select>
                <el-input v-model="replyContent" type="textarea" :rows="3" placeholder="回复用户..." />
                <div class="reply-actions">
                  <el-button type="primary" :loading="sending" @click="reply">发送回复</el-button>
                </div>
              </el-tab-pane>

              <el-tab-pane :label="`AI 上下文(${detail.aiContext.length})`">
                <el-empty v-if="detail.aiContext.length === 0" description="无关联 AI 会话" />
                <div v-for="(msg, index) in detail.aiContext" :key="index" class="ai-msg">
                  <el-tag size="small" :type="msg.role === 'user' ? 'warning' : 'success'">
                    {{ msg.role === 'user' ? '用户' : 'AI' }}
                  </el-tag>
                  <span>{{ msg.content }}</span>
                </div>
              </el-tab-pane>

              <el-tab-pane label="操作流水">
                <el-timeline>
                  <el-timeline-item
                    v-for="log in detail.logs"
                    :key="log.id"
                    :timestamp="formatTime(log.createTime)"
                  >
                    {{ log.action }} · {{ log.detail }}
                  </el-timeline-item>
                </el-timeline>
              </el-tab-pane>
            </el-tabs>
          </template>
          <el-empty v-else description="请选择左侧工单" />
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="transferVisible" title="转派工单" width="420px">
      <el-form label-width="80px">
        <el-form-item label="目标客服">
          <el-select v-model="transferTarget" placeholder="请选择客服" style="width: 100%">
            <el-option
              v-for="agent in agentOptions"
              :key="agent.id"
              :label="`${agent.nickname}（${agent.phone || agent.id}）`"
              :value="agent.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="转派原因">
          <el-input v-model="transferReason" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="transferVisible = false">取消</el-button>
        <el-button type="primary" :loading="transferring" @click="confirmTransfer">确认转派</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="policyVisible" title="平台规则库" size="480px">      <el-input v-model="policyKeyword" placeholder="按编号 / 标题 / 关键词搜索" @keyup.enter="searchPolicies" />
      <el-button class="policy-search" @click="searchPolicies">查询</el-button>
      <el-collapse>
        <el-collapse-item v-for="policy in policies" :key="policy.code" :title="`${policy.code} ${policy.title}`">
          <div class="policy-meta">
            关键词：{{ policy.keywords }} · v{{ policy.version }}
            · 优先级 {{ policy.priority }}
            · {{ { ALL: '全部', CHAT: 'AI 对话', TICKET: '工单归类' }[policy.scope] || policy.scope }}
            · 命中 {{ policy.hitCount || 0 }} 次
          </div>
          <div class="policy-answer">{{ policy.answer }}</div>
        </el-collapse-item>
      </el-collapse>
    </el-drawer>
  </div>
</template>

<style scoped>
.workbench {
  padding: 16px;
}
.stats {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}
.stat {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: #606266;
}
.stat b {
  font-size: 20px;
}
.danger {
  color: #f56c6c;
}
.success {
  color: #67c23a;
}
.toolbar {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 12px;
}
.detail-card {
  min-height: 660px;
}
.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.ticket-no {
  font-size: 18px;
  font-weight: 600;
}
.sub {
  color: #909399;
  font-size: 12px;
  margin-top: 4px;
}
.messages {
  max-height: 300px;
  overflow-y: auto;
  margin-bottom: 12px;
}
.message {
  display: flex;
  margin-bottom: 10px;
}
.message.agent {
  justify-content: flex-end;
}
.bubble {
  max-width: 78%;
  background: #f4f4f5;
  border-radius: 6px;
  padding: 8px 10px;
}
.message.agent .bubble {
  background: #ecf5ff;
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
.reply-actions {
  margin-top: 8px;
  text-align: right;
}
.ai-msg {
  display: flex;
  gap: 8px;
  padding: 6px 0;
  border-bottom: 1px dashed #ebeef5;
  line-height: 1.6;
}
.policy-search {
  margin: 8px 0;
}
.policy-meta {
  color: #909399;
  font-size: 12px;
  margin-bottom: 6px;
}
.policy-answer {
  white-space: pre-wrap;
  line-height: 1.7;
}
</style>
