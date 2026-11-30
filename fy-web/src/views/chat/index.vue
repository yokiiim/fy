<script setup>
import { ref, nextTick, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { streamChat, stopChat, confirmAction } from '../../api/chat'
import { createTicket } from '../../api/ticket'
import { useUserStore } from '../../stores/user'

const SESSION_KEY = 'fy_chat_session_id'

const router = useRouter()
const userStore = useUserStore()

const sessionId = ref('')
const messages = ref([])
const input = ref('')
const sending = ref(false)
const listRef = ref(null)
let controller = null

const examples = [
  '缓存穿透和缓存雪崩有什么区别？',
  '排行榜用什么数据类型实现？',
  '怎么开发票？',
  '我报名了哪些课程？',
]

const lastQuestion = computed(() => {
  for (let i = messages.value.length - 1; i >= 0; i -= 1) {
    if (messages.value[i].role === 'user') return messages.value[i].content
  }
  return '转人工咨询'
})

function newSessionId() {
  if (window.crypto?.randomUUID) return window.crypto.randomUUID().replace(/-/g, '')
  return `s${Date.now()}${Math.floor(Math.random() * 10000)}`
}

function initSession() {
  const saved = localStorage.getItem(SESSION_KEY)
  sessionId.value = saved || newSessionId()
  localStorage.setItem(SESSION_KEY, sessionId.value)
}

function newConversation() {
  if (sending.value) return
  sessionId.value = newSessionId()
  localStorage.setItem(SESSION_KEY, sessionId.value)
  messages.value = []
}

async function scrollToBottom() {
  await nextTick()
  if (listRef.value) {
    listRef.value.scrollTop = listRef.value.scrollHeight
  }
}

async function sendPrompt(text) {
  const question = (text ?? input.value).trim()
  if (!question || sending.value) return
  input.value = ''
  messages.value.push({ role: 'user', content: question })
  // 占位的助手消息：流式文本直接追加到这里
  const target = { role: 'assistant', content: '', citations: [], transferable: false, ticketNo: '', confirm: null }
  messages.value.push(target)
  sending.value = true
  controller = new AbortController()
  await scrollToBottom()

  try {
    await streamChat({
      question,
      sessionId: sessionId.value,
      signal: controller.signal,
      onEvent: event => {
        const type = event?.eventType
        if (type === 1001) {
          target.content += typeof event.eventData === 'string' ? event.eventData : ''
        } else if (type === 1003) {
          const data = event.eventData || {}
          if (Array.isArray(data.ragCitations)) {
            target.citations = data.ragCitations
          }
        } else if (type === 1004) {
          const data = typeof event.eventData === 'string'
            ? safeParse(event.eventData)
            : (event.eventData || {})
          target.transferable = !!data.transferable
          target.ticketNo = data.ticketNo || ''
          target.policyCode = data.policyCode || ''
        } else if (type === 1005) {
          const data = typeof event.eventData === 'string'
            ? safeParse(event.eventData)
            : (event.eventData || {})
          if (data.confirmToken) {
            target.confirm = { ...data, status: 'pending', resultText: '', error: '' }
          }
        }
        scrollToBottom()
      },
    })
  } catch (error) {
    if (error.name === 'AbortError') {
      if (!target.content) target.content = '已停止生成'
    } else {
      ElMessage.error(error.message || '对话失败，请稍后再试')
      if (!target.content) target.content = '服务暂时不可用，请稍后再试'
    }
  } finally {
    sending.value = false
    controller = null
    scrollToBottom()
  }
}

async function stop() {
  if (!sending.value) return
  controller?.abort()
  try {
    await stopChat(sessionId.value)
  } catch (e) {
    // 忽略：仅用于通知服务端停止
  }
  sending.value = false
}

async function askHuman(message) {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: '/chat' } })
    return
  }
  try {
    const ticket = await createTicket({ question: lastQuestion.value, sessionId: sessionId.value })
    message.ticketNo = ticket.ticketNo
    ElMessage.success(`已提交工单 ${ticket.ticketNo}`)
  } catch (e) {
    // 拦截器已提示
  }
}

const TOOL_RESULT_TEXT = {
  favoriteCourse: '已加入「我的收藏」',
  addCourseToCart: '已加入购物车',
}

async function confirmWrite(message) {
  const confirm = message.confirm
  if (!confirm || confirm.status !== 'pending') return
  confirm.status = 'loading'
  try {
    const data = await confirmAction(confirm.confirmToken)
    const payload = data?.result || {}
    if (payload.success === false || payload.error) {
      confirm.status = 'failed'
      confirm.error = payload.error || '执行失败，请稍后重试'
      return
    }
    confirm.status = 'done'
    confirm.resultText = TOOL_RESULT_TEXT[confirm.toolName] || '操作已执行'
  } catch (e) {
    confirm.status = 'failed'
    confirm.error = e.message || '确认失败，请重新发起'
  }
  scrollToBottom()
}

function cancelWrite(message) {
  if (message.confirm) {
    message.confirm.status = 'cancelled'
  }
}

function safeParse(text) {
  try {
    return JSON.parse(text)
  } catch (e) {
    return {}
  }
}

function handleEnter(event) {
  // Enter 发送，Shift+Enter 换行
  if (!event.shiftKey) {
    event.preventDefault()
    sendPrompt()
  }
}

onMounted(initSession)
</script>

<template>
  <div class="chat-page">
    <div class="chat-card">
      <div class="chat-header">
        <div>
          <div class="title">AI 学习助手</div>
          <div class="sub">课程问题走知识库并给出出处；退款、发票等按平台规则回答</div>
        </div>
        <el-button size="small" @click="newConversation">新建对话</el-button>
      </div>

      <div ref="listRef" class="messages">
        <div v-if="messages.length === 0" class="empty">
          <div class="empty-title">可以这样问我</div>
          <div class="examples">
            <el-button
              v-for="item in examples"
              :key="item"
              size="small"
              round
              @click="sendPrompt(item)"
            >
              {{ item }}
            </el-button>
          </div>
        </div>

        <div v-for="(message, index) in messages" :key="index" class="message" :class="message.role">
          <div class="avatar">{{ message.role === 'user' ? '我' : 'AI' }}</div>
          <div class="body">
            <div v-if="message.content" class="bubble">{{ message.content }}</div>
            <div v-else-if="sending && message.role === 'assistant'" class="bubble thinking">
              正在思考…
            </div>

            <div v-if="message.citations && message.citations.length" class="citations">
              <span class="citation-label">参考来源</span>
              <router-link
                v-for="(cite, i) in message.citations"
                :key="i"
                :to="`/course/${cite.courseId}`"
                class="citation"
              >
                {{ cite.title }}<span v-if="cite.score"> · {{ Number(cite.score).toFixed(2) }}</span>
              </router-link>
            </div>

            <div v-if="message.role === 'assistant' && (message.transferable || message.ticketNo)" class="transfer">
              <template v-if="message.ticketNo">
                <el-alert type="success" :closable="false" show-icon>
                  <template #title>
                    已转接人工，工单号 {{ message.ticketNo }}
                    <router-link to="/support" class="link">查看进度</router-link>
                  </template>
                </el-alert>
              </template>
              <template v-else>
                <el-button size="small" plain type="warning" @click="askHuman(message)">
                  转人工
                </el-button>
                <span class="transfer-tip">需要人工核查订单或账号时使用</span>
              </template>
            </div>

            <div v-if="message.confirm" class="confirm-card">
              <div class="confirm-title">写操作待确认</div>
              <div class="confirm-text">{{ message.confirm.confirmText }}</div>
              <div v-if="message.confirm.status === 'pending'" class="confirm-actions">
                <el-button size="small" type="primary" @click="confirmWrite(message)">确认执行</el-button>
                <el-button size="small" @click="cancelWrite(message)">取消</el-button>
              </div>
              <div v-else-if="message.confirm.status === 'loading'" class="confirm-tip">执行中…</div>
              <div v-else-if="message.confirm.status === 'done'" class="confirm-result success">
                {{ message.confirm.resultText }}
              </div>
              <div v-else-if="message.confirm.status === 'failed'" class="confirm-result error">
                {{ message.confirm.error }}
              </div>
              <div v-else class="confirm-tip">已取消，本次操作不会执行</div>
            </div>
          </div>
        </div>
      </div>

      <div class="input-area">
        <el-input
          v-model="input"
          type="textarea"
          :rows="2"
          resize="none"
          maxlength="500"
          placeholder="输入问题，Enter 发送，Shift+Enter 换行"
          @keydown.enter="handleEnter"
        />
        <div class="actions">
          <el-button v-if="sending" @click="stop">停止生成</el-button>
          <el-button type="primary" :disabled="sending || !input.trim()" @click="sendPrompt()">
            发送
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.chat-page {
  display: flex;
  justify-content: center;
}
.chat-card {
  width: 100%;
  max-width: 900px;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  height: calc(100vh - 60px - 48px);
}
.chat-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #ebeef5;
}
.title {
  font-size: 16px;
  font-weight: 600;
}
.sub {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}
.messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
}
.empty {
  text-align: center;
  margin-top: 60px;
}
.empty-title {
  color: #909399;
  margin-bottom: 16px;
}
.examples {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
}
.message {
  display: flex;
  gap: 10px;
  margin-bottom: 18px;
}
.message.user {
  flex-direction: row-reverse;
}
.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #ecf5ff;
  color: #409eff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  flex-shrink: 0;
}
.message.user .avatar {
  background: #f0f9eb;
  color: #67c23a;
}
.body {
  max-width: 76%;
}
.bubble {
  padding: 10px 14px;
  border-radius: 8px;
  background: #f4f4f5;
  white-space: pre-wrap;
  line-height: 1.7;
  word-break: break-word;
}
.message.user .bubble {
  background: #ecf5ff;
}
.thinking {
  color: #909399;
}
.citations {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.citation-label {
  font-size: 12px;
  color: #909399;
}
.citation {
  font-size: 12px;
  color: #409eff;
  background: #f0f7ff;
  border-radius: 4px;
  padding: 2px 8px;
  text-decoration: none;
}
.transfer {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.transfer-tip {
  font-size: 12px;
  color: #909399;
}
.confirm-card {
  margin-top: 10px;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  padding: 12px 14px;
  background: #fafcff;
}
.confirm-title {
  font-size: 12px;
  color: #e6a23c;
  font-weight: 600;
  margin-bottom: 6px;
}
.confirm-text {
  line-height: 1.6;
  margin-bottom: 10px;
}
.confirm-actions {
  display: flex;
  gap: 8px;
}
.confirm-tip {
  font-size: 12px;
  color: #909399;
}
.confirm-result {
  font-size: 13px;
}
.confirm-result.success {
  color: #67c23a;
}
.confirm-result.error {
  color: #f56c6c;
}
.link {
  margin-left: 8px;
  color: #409eff;
}
.input-area {
  border-top: 1px solid #ebeef5;
  padding: 12px 20px 16px;
}
.actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
}
</style>
