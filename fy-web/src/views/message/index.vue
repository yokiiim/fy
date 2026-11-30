<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getMessages, getUnreadCount, readMessage, readAllMessages } from '../../api/message'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const loading = ref(true)
const messages = ref([])
const total = ref(0)
const unread = ref(0)
const page = ref(1)
const pageSize = 10
const expandedId = ref(null)

const typeText = { 1: '系统通知', 2: '评论回复', 3: '作业批改', 4: '私信' }
const typeTag = { 1: 'info', 2: 'success', 3: 'warning', 4: 'primary' }

async function load() {
  loading.value = true
  try {
    const result = await getMessages({
      pageNum: page.value,
      pageSize,
    })
    messages.value = result.records || []
    total.value = result.total || 0
    unread.value = await getUnreadCount()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

// 点击消息：未读则标记已读，再展开内容
async function openMessage(message) {
  expandedId.value = expandedId.value === message.id ? null : message.id
  if (message.isRead === 0) {
    try {
      await readMessage(message.id)
      message.isRead = 1
      unread.value = Math.max(0, unread.value - 1)
    } catch (e) {
      // 错误提示已由 request 拦截器统一弹出
    }
  }
}

// 全部已读
async function handleReadAll() {
  try {
    await readAllMessages()
    messages.value.forEach((m) => { m.isRead = 1 })
    unread.value = 0
    ElMessage.success('已全部标记为已读')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function handlePage(value) {
  page.value = value
  load()
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(load)
</script>

<template>
  <div class="message-page">
    <div class="page-header">
      <h2 class="title">消息中心</h2>
      <span class="sub">未读 {{ unread }} 条</span>
      <el-button v-if="unread > 0" size="small" @click="handleReadAll">全部已读</el-button>
    </div>

    <el-card shadow="never">
      <div v-loading="loading">
        <el-empty v-if="!loading && messages.length === 0" description="暂无消息" />

        <div
          v-for="message in messages"
          :key="message.id"
          class="msg-item"
          :class="{ unread: message.isRead === 0 }"
          @click="openMessage(message)"
        >
          <span class="dot" :class="{ show: message.isRead === 0 }"></span>
          <div class="msg-main">
            <div class="msg-head">
              <span class="msg-title">{{ message.title || typeText[message.type] }}</span>
              <el-tag size="small" :type="typeTag[message.type] || 'info'">
                {{ typeText[message.type] || '消息' }}
              </el-tag>
              <span class="msg-time">{{ formatTime(message.createTime) }}</span>
            </div>
            <div class="msg-content" :class="{ expanded: expandedId === message.id }">
              {{ message.content }}
            </div>
          </div>
        </div>

        <div v-if="total > pageSize" class="msg-pager">
          <el-pagination
            background
            layout="prev, pager, next"
            :total="total"
            :page-size="pageSize"
            :current-page="page"
            @current-change="handlePage"
          />
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.message-page {
  max-width: 880px;
}

.page-header {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 20px;
}

.title {
  margin: 0;
  font-size: 20px;
}

.sub {
  font-size: 13px;
  color: #909399;
}

.msg-item {
  display: flex;
  gap: 10px;
  padding: 14px 12px;
  border-bottom: 1px solid #f0f0f0;
  cursor: pointer;
  border-radius: 4px;
}

.msg-item:hover {
  background: #fafbfc;
}

.msg-item.unread .msg-title {
  font-weight: 600;
  color: #303133;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-top: 8px;
  flex-shrink: 0;
  background: transparent;
}

.dot.show {
  background: #f56c6c;
}

.msg-main {
  flex: 1;
  min-width: 0;
}

.msg-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.msg-title {
  font-size: 14px;
  color: #606266;
}

.msg-time {
  margin-left: auto;
  font-size: 12px;
  color: #c0c4cc;
}

.msg-content {
  font-size: 13px;
  color: #909399;
  line-height: 1.7;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-content.expanded {
  white-space: pre-wrap;
  color: #606266;
}

.msg-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
