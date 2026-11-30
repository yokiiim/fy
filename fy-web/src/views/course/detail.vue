<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getCourseDetail,
  toggleFavorite,
  addCart,
  getCourseSessions,
  getMyEnrolledSessions,
  enrollSession,
} from '../../api/course'
import { reportProgress, getMyLessons, getProgress } from '../../api/learning'
import { getNotes, addNote, deleteNote } from '../../api/note'
import {
  getReviews,
  getReplies,
  addReview,
  replyReview,
  voteReview,
  getRatingSummary,
  rateCourse,
} from '../../api/review'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const courseId = route.params.id

const loading = ref(false)
const detail = ref(null)
const activeSection = ref(null)
const openChapters = ref([])
const videoRef = ref(null)
const lastReportMoment = ref(0)

const course = computed(() => detail.value?.course || {})
const teacher = computed(() => detail.value?.teacher)
const catalogue = computed(() => detail.value?.catalogue || [])
const learnedIds = ref(new Set())
// 小节 -> 上次播放位置（秒），用于断点续播
const resumeMap = ref({})
const pendingSeek = ref(0)
// 是否为免费课程（免费课无需下单）
const isFreeCourse = computed(() => course.value.isFree === 1 || course.value.price === 0)

function goBuy() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: `/trade/order/${courseId}` } })
    return
  }
  router.push(`/trade/order/${courseId}`)
}

// 结业考试：未登录先登录，登录后回到考试页
function goExam() {
  const target = `/exam/${courseId}`
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: target } })
    return
  }
  router.push(target)
}

// 课程作业：未登录先登录
function goHomework() {
  const target = `/homework/${courseId}`
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: target } })
    return
  }
  router.push(target)
}

// 收藏 / 取消收藏（重复点击即取消）
async function handleFavorite() {
  if (!requireLogin()) return
  try {
    const added = await toggleFavorite(courseId)
    ElMessage.success(added ? '收藏成功' : '已取消收藏')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 加入购物车
async function handleAddCart() {
  if (!requireLogin()) return
  try {
    await addCart(courseId)
    ElMessage.success('已加入购物车')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 视频地址：登录用户带 token 精确鉴权；游客只能看免费试看小节
const videoSrc = computed(() => {
  if (!activeSection.value) return ''
  const base = `/api/course/video/${activeSection.value.id}`
  return userStore.isLogin ? `${base}?token=${encodeURIComponent(userStore.token)}` : base
})

async function load() {
  loading.value = true
  try {
    detail.value = await getCourseDetail(courseId)
    openChapters.value = catalogue.value.map((_, i) => i)
    // 登录用户加载已学小节与播放位置
    if (userStore.isLogin) {
      const [lessons, progress] = await Promise.all([
        getMyLessons(courseId),
        getProgress(courseId),
      ])
      learnedIds.value = new Set(
        (lessons || []).filter((l) => l.learned === 1).map((l) => l.sectionId)
      )
      const map = {}
      ;(progress || []).forEach((p) => {
        if (p.moment > 0) map[p.sectionId] = p.moment
      })
      resumeMap.value = map
    }
    playSection(findFirstFreeSection())
    if (course.value.courseMode === 2) {
      loadSessions()
    }
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

// 默认播放第一个免费试看小节
function findFirstFreeSection() {
  for (const chapter of catalogue.value) {
    for (const section of chapter.children || []) {
      if (section.free === 1) return section
    }
  }
  return null
}

function playSection(section) {
  activeSection.value = section
  lastReportMoment.value = 0
  pendingSeek.value = section ? resumeMap.value[section.id] || 0 : 0
}

// 视频元数据加载完成：跳转到上次播放位置
function handleLoadedMetadata() {
  const video = videoRef.value
  if (!video || !pendingSeek.value) return
  const target = Math.min(pendingSeek.value, Math.max(0, Math.floor(video.duration) - 1))
  if (target > 0) {
    video.currentTime = target
    ElMessage.info(`已从上次位置 ${formatDuration(target)} 继续播放`)
  }
  pendingSeek.value = 0
}

// 播放进度上报（节流：每 15 秒上报一次）
function handleTimeUpdate() {
  const video = videoRef.value
  if (!video) return
  const current = Math.floor(video.currentTime)
  if (current - lastReportMoment.value >= 15) {
    lastReportMoment.value = current
    doReport(current, false)
  }
}

// 播放到结尾：标记该小节学完
function handleEnded() {
  const video = videoRef.value
  const current = video ? Math.floor(video.currentTime) : 0
  doReport(current, true)
}

// 播放失败：常见原因是未购买该小节或视频文件未就绪，给出明确提示
function handleVideoError() {
  ElMessage.warning('无法播放该小节，请确认已购买该课程，或视频文件已放置到 videos 目录')
}

async function doReport(moment, finished) {
  // 游客无学习记录，不上报进度
  if (!activeSection.value || !userStore.isLogin) return
  try {
    await reportProgress({
      courseId: Number(courseId),
      sectionId: activeSection.value.id,
      moment,
      finished,
    })
  } catch (e) {
    // 上报失败（如未购买）不打断播放
  }
}

// ============ 学习笔记 ============
const notesDrawer = ref(false)
const notesLoading = ref(false)
const notes = ref([])
const noteContent = ref('')
const noteSubmitting = ref(false)

const sectionNotes = computed(() =>
  notes.value.filter((n) => String(n.sectionId) === String(activeSection.value?.id))
)

function formatNoteTime(time) {
  return String(time || '').replace('T', ' ').slice(0, 16)
}

async function loadNotes() {
  if (!userStore.isLogin) return
  notesLoading.value = true
  try {
    notes.value = (await getNotes(courseId)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    notesLoading.value = false
  }
}

function openNotes() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: `/course/${courseId}` } })
    return
  }
  notesDrawer.value = true
  loadNotes()
}

async function handleAddNote() {
  if (!activeSection.value) return
  const content = noteContent.value.trim()
  if (!content) {
    ElMessage.warning('请输入笔记内容')
    return
  }
  noteSubmitting.value = true
  try {
    await addNote({
      courseId: Number(courseId),
      sectionId: activeSection.value.id,
      content,
    })
    ElMessage.success('笔记已保存')
    noteContent.value = ''
    await loadNotes()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    noteSubmitting.value = false
  }
}

async function handleDeleteNote(note) {
  try {
    await ElMessageBox.confirm('确定删除这条笔记吗？', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteNote(note.id)
    ElMessage.success('已删除')
    await loadNotes()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 价格（分）转展示文案
function formatPrice(price, isFree) {
  if (isFree === 1 || price === 0 || price == null) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

// 时长（秒）转 mm:ss
function formatDuration(seconds) {
  if (!seconds) return ''
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

// 评分（45 = 4.5 分）
function formatScore(score) {
  if (score == null) return '暂无评分'
  return `${(score / 10).toFixed(1)} 分`
}

const modeText = { 1: '线上', 2: '线下' }
const typeText = { 1: '直播课', 2: '录播课' }

// ============ 线下场次 ============
const sessions = ref([])
const enrolledSessionIds = ref([])
const sessionLoading = ref(false)
const enrollingId = ref(null)

async function loadSessions() {
  sessionLoading.value = true
  try {
    const [list, mine] = await Promise.all([
      getCourseSessions(courseId),
      userStore.isLogin ? getMyEnrolledSessions(courseId) : Promise.resolve([]),
    ])
    sessions.value = list || []
    enrolledSessionIds.value = mine || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    sessionLoading.value = false
  }
}

function isFull(session) {
  return session.capacity > 0 && (session.enrolled || 0) >= session.capacity
}

function formatSessionTime(time) {
  return String(time || '').replace('T', ' ').slice(0, 16)
}

async function handleEnroll(session) {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: `/course/${courseId}` } })
    return
  }
  enrollingId.value = session.id
  try {
    await enrollSession(session.id)
    ElMessage.success('报名成功')
    await loadSessions()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    enrollingId.value = null
  }
}

// ============ 课程评价 ============
const reviewLoading = ref(false)
const reviews = ref([])
const reviewTotal = ref(0)
const reviewPage = ref(1)
const reviewPageSize = 5
const summary = ref({ ratingCount: 0, avgScore: 0, distribution: {} })
const reviewForm = ref({ score: 5, content: '' })
const submitting = ref(false)
const replyTarget = ref(null)
const replyContent = ref('')

// 评分汇总
async function loadSummary() {
  try {
    summary.value = (await getRatingSummary(courseId)) || summary.value
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 评论列表（同时加载每条评论的回复）
async function loadReviews() {
  reviewLoading.value = true
  try {
    const page = await getReviews(courseId, {
      pageNum: reviewPage.value,
      pageSize: reviewPageSize,
    })
    reviewTotal.value = page.total || 0
    const records = page.records || []
    reviews.value = await Promise.all(
      records.map(async item => {
        try {
          return { ...item, replies: (await getReplies(item.id)) || [] }
        } catch (e) {
          return { ...item, replies: [] }
        }
      })
    )
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    reviewLoading.value = false
  }
}

// 未登录则跳登录页
function requireLogin() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return false
  }
  return true
}

// 发表评价：先打分，再写入评论
async function submitReview() {
  if (!requireLogin()) return
  if (!reviewForm.value.content.trim()) {
    ElMessage.warning('请输入评价内容')
    return
  }

  submitting.value = true
  try {
    await rateCourse(courseId, { score: reviewForm.value.score })
    await addReview(courseId, {
      score: reviewForm.value.score,
      content: reviewForm.value.content.trim(),
    })
    ElMessage.success('评价成功')
    reviewForm.value = { score: 5, content: '' }
    reviewPage.value = 1
    await Promise.all([loadSummary(), loadReviews()])
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function toggleReply(review) {
  if (!requireLogin()) return
  replyTarget.value = replyTarget.value === review.id ? null : review.id
  replyContent.value = ''
}

async function submitReply(review) {
  if (!replyContent.value.trim()) {
    ElMessage.warning('请输入回复内容')
    return
  }
  try {
    await replyReview(review.id, { content: replyContent.value.trim() })
    ElMessage.success('回复成功')
    replyTarget.value = null
    replyContent.value = ''
    loadReviews()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 点赞/点踩：type=1 赞，0 踩
async function handleVote(review, type) {
  if (!requireLogin()) return
  try {
    await voteReview(review.id, type)
    loadReviews()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function handleReviewPage(page) {
  reviewPage.value = page
  loadReviews()
}

// 星级占比
function percentOf(count) {
  const total = summary.value.ratingCount || 0
  return total ? Math.round((count / total) * 100) : 0
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ') : ''
}

onMounted(() => {
  load()
  loadSummary()
  loadReviews()
})
</script>

<template>
  <div v-loading="loading">
    <el-card shadow="never" class="info-card">
      <h2 class="name">{{ course.name || '课程详情' }}</h2>
      <div class="tags">
        <el-tag type="danger">{{ formatPrice(course.price, course.isFree) }}</el-tag>
        <el-tag type="warning">{{ formatScore(course.score) }}</el-tag>
        <el-tag>{{ modeText[course.courseMode] || '线上' }}</el-tag>
        <el-tag type="info">{{ typeText[course.courseType] || '录播课' }}</el-tag>
        <span class="count">{{ course.studentCount || 0 }} 人在学</span>
      </div>
      <p v-if="teacher" class="teacher">
        讲师：{{ teacher.name }}<template v-if="teacher.title"> · {{ teacher.title }}</template>
      </p>
      <p class="intro">{{ course.intro || '暂无课程简介' }}</p>
      <div class="buy-bar">
        <el-button v-if="!isFreeCourse" type="danger" @click="goBuy">
          立即购买 {{ formatPrice(course.price, course.isFree) }}
        </el-button>
        <el-button @click="handleAddCart">加入购物车</el-button>
        <el-button @click="handleFavorite">收藏</el-button>
        <el-button @click="goExam">结业考试</el-button>
        <el-button @click="goHomework">课程作业</el-button>
      </div>
    </el-card>

    <el-row :gutter="16" class="body">
      <el-col :xs="24" :md="10">
        <el-card shadow="never" header="课程目录">
          <el-collapse v-model="openChapters">
            <el-collapse-item v-for="(chapter, ci) in catalogue" :key="chapter.id" :name="ci">
              <template #title>第{{ ci + 1 }}章 {{ chapter.name }}</template>
              <div
                v-for="section in chapter.children || []"
                :key="section.id"
                class="section"
                :class="{ active: activeSection?.id === section.id }"
                @click="playSection(section)"
              >
                <span class="section-name">{{ section.name }}</span>
                <span class="section-meta">
                  <el-tag v-if="learnedIds.has(section.id)" size="small" type="info">已学</el-tag>
                  <el-tag v-if="section.free === 1" size="small" type="success">免费试看</el-tag>
                  <span class="duration">{{ formatDuration(section.duration) }}</span>
                </span>
              </div>
            </el-collapse-item>
          </el-collapse>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="14">
        <el-card shadow="never" class="player-card">
          <div v-if="activeSection" class="player-toolbar">
            <span class="player-title">{{ activeSection.title }}</span>
            <el-button size="small" @click="openNotes">学习笔记</el-button>
          </div>
          <video
            ref="videoRef"
            v-if="activeSection"
            :key="activeSection.id"
            :src="videoSrc"
            controls
            class="player"
            @loadedmetadata="handleLoadedMetadata"
            @timeupdate="handleTimeUpdate"
            @ended="handleEnded"
            @error="handleVideoError"
          />
          <el-empty v-else description="请选择要播放的小节" />
        </el-card>

        <el-drawer v-model="notesDrawer" title="学习笔记" size="360px">
          <div v-loading="notesLoading">
            <div class="note-section-name">{{ activeSection?.title }}</div>
            <el-input
              v-model="noteContent"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="记录本小节的重点…"
            />
            <el-button
              type="primary"
              size="small"
              class="note-add"
              :loading="noteSubmitting"
              @click="handleAddNote"
            >
              添加笔记
            </el-button>

            <div v-for="note in sectionNotes" :key="note.id" class="note-item">
              <div class="note-content">{{ note.content }}</div>
              <div class="note-meta">
                <span>{{ formatNoteTime(note.createTime) }}</span>
                <el-button link type="danger" size="small" @click="handleDeleteNote(note)">删除</el-button>
              </div>
            </div>
            <el-empty
              v-if="!notesLoading && sectionNotes.length === 0"
              description="本小节还没有笔记"
              :image-size="60"
            />
          </div>
        </el-drawer>
      </el-col>
    </el-row>

    <el-card v-if="course.courseMode === 2" v-loading="sessionLoading" shadow="never" class="session-card">
      <template #header>
        <span>线下场次</span>
      </template>

      <el-empty
        v-if="!sessionLoading && sessions.length === 0"
        description="暂无场次安排"
        :image-size="60"
      />

      <div v-for="session in sessions" :key="session.id" class="session-row">
        <div class="session-main">
          <div class="session-title">{{ session.title }}</div>
          <div class="session-meta">
            {{ formatSessionTime(session.startTime) }} ~ {{ formatSessionTime(session.endTime) }}
          </div>
          <div class="session-meta">{{ session.address }}</div>
        </div>
        <div class="session-side">
          <span class="session-count">
            已报 {{ session.enrolled || 0 }} / {{ session.capacity > 0 ? session.capacity : '不限' }}
          </span>
          <el-tag v-if="enrolledSessionIds.includes(session.id)" type="success" size="small">
            已报名
          </el-tag>
          <el-button
            v-else
            type="primary"
            size="small"
            :disabled="session.status !== 1 || isFull(session)"
            :loading="enrollingId === session.id"
            @click="handleEnroll(session)"
          >
            {{ isFull(session) ? '已满员' : session.status === 1 ? '立即报名' : '已结束' }}
          </el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="review-card">
      <template #header>
        <div class="review-header">
          <span>课程评价</span>
          <span class="review-header-sub">
            共 {{ reviewTotal }} 条 · 平均 {{ summary.avgScore || 0 }} 分
          </span>
        </div>
      </template>

      <el-row :gutter="32">
        <el-col :xs="24" :md="8">
          <div class="rating-summary">
            <div class="avg">{{ summary.avgScore || 0 }}<span class="avg-unit">分</span></div>
            <el-rate :model-value="Math.round(summary.avgScore || 0)" disabled />
            <div class="rating-total">{{ summary.ratingCount || 0 }} 人评分</div>
          </div>
          <div class="dist">
            <div v-for="star in [5, 4, 3, 2, 1]" :key="star" class="dist-row">
              <span class="dist-label">{{ star }}星</span>
              <el-progress
                :percentage="percentOf(summary.distribution?.[star + '星'] || 0)"
                :show-text="false"
                :stroke-width="6"
              />
              <span class="dist-num">{{ summary.distribution?.[star + '星'] || 0 }}</span>
            </div>
          </div>
        </el-col>

        <el-col :xs="24" :md="16">
          <div class="publish">
            <div class="publish-title">写下你的评价</div>
            <el-rate v-model="reviewForm.score" />
            <el-input
              v-model="reviewForm.content"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="课程讲得怎么样？对其他人有帮助吗？"
            />
            <el-button type="primary" :loading="submitting" @click="submitReview">
              {{ userStore.isLogin ? '发表评价' : '登录后评价' }}
            </el-button>
          </div>
        </el-col>
      </el-row>

      <el-divider />

      <div v-loading="reviewLoading">
        <el-empty
          v-if="!reviewLoading && reviews.length === 0"
          description="暂无评价，来做第一个评价的人吧"
        />

        <div v-for="item in reviews" :key="item.id" class="review-item">
          <div class="review-head">
            <span class="review-user">学员 {{ item.userId }}</span>
            <el-rate v-if="item.score" :model-value="item.score" disabled size="small" />
            <span class="review-time">{{ formatTime(item.createTime) }}</span>
          </div>
          <p class="review-content">{{ item.content }}</p>

          <div class="review-actions">
            <el-button link size="small" @click="handleVote(item, 1)">
              赞 {{ item.likeCount || 0 }}
            </el-button>
            <el-button link size="small" @click="handleVote(item, 0)">
              踩 {{ item.dislikeCount || 0 }}
            </el-button>
            <el-button link size="small" @click="toggleReply(item)">回复</el-button>
          </div>

          <div v-if="replyTarget === item.id" class="reply-box">
            <el-input
              v-model="replyContent"
              size="small"
              :placeholder="`回复学员 ${item.userId}`"
              @keyup.enter="submitReply(item)"
            />
            <el-button size="small" type="primary" @click="submitReply(item)">发送</el-button>
          </div>

          <div v-if="item.replies?.length" class="replies">
            <div v-for="reply in item.replies" :key="reply.id" class="reply-item">
              <span class="reply-user">学员 {{ reply.userId }}：</span>{{ reply.content }}
            </div>
          </div>
        </div>

        <div v-if="reviewTotal > reviewPageSize" class="review-pager">
          <el-pagination
            background
            layout="prev, pager, next"
            :total="reviewTotal"
            :page-size="reviewPageSize"
            :current-page="reviewPage"
            @current-change="handleReviewPage"
          />
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.info-card {
  margin-bottom: 16px;
}

.name {
  margin: 0 0 12px;
  font-size: 22px;
}

.tags {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.count {
  font-size: 13px;
  color: #909399;
}

.teacher {
  margin: 0 0 8px;
  color: #606266;
}

.intro {
  margin: 0;
  color: #606266;
  line-height: 1.6;
}

.buy-bar {
  margin-top: 16px;
  display: flex;
  gap: 12px;
}

.body {
  align-items: flex-start;
}

.section {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 4px;
  cursor: pointer;
}

.section:hover {
  background: #f5f7fa;
}

.section.active {
  background: #ecf5ff;
}

.section-name {
  color: #303133;
}

.section-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.duration {
  font-size: 12px;
  color: #909399;
}

.player-card {
  min-height: 360px;
}

.player {
  width: 100%;
  background: #000;
  border-radius: 4px;
}

.player-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.player-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.note-section-name {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 12px;
}

.note-add {
  margin: 12px 0 20px;
}

.note-item {
  border-top: 1px solid #ebeef5;
  padding: 12px 0;
}

.note-content {
  font-size: 14px;
  color: #303133;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.note-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
}

/* 线下场次 */
.session-card {
  margin-top: 16px;
}

.session-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid #ebeef5;
}

.session-row:last-child {
  border-bottom: none;
}

.session-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 4px;
}

.session-meta {
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
}

.session-side {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.session-count {
  font-size: 12px;
  color: #606266;
}

/* 课程评价 */
.review-card {
  margin-top: 16px;
}

.review-header {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.review-header-sub {
  font-size: 13px;
  color: #909399;
}

.rating-summary {
  text-align: center;
  margin-bottom: 16px;
}

.avg {
  font-size: 32px;
  font-weight: 600;
  color: #303133;
}

.avg-unit {
  font-size: 14px;
  color: #909399;
  margin-left: 2px;
}

.rating-total {
  font-size: 12px;
  color: #909399;
}

.dist {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.dist-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dist-label {
  width: 32px;
  font-size: 12px;
  color: #909399;
}

.dist-row :deep(.el-progress) {
  flex: 1;
}

.dist-num {
  width: 28px;
  font-size: 12px;
  color: #909399;
  text-align: right;
}

.publish {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
}

.publish-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.publish :deep(.el-textarea) {
  width: 100%;
}

.review-item {
  padding: 14px 0;
  border-bottom: 1px solid #f0f0f0;
}

.review-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.review-user {
  font-size: 14px;
  font-weight: 500;
  color: #303133;
}

.review-time {
  margin-left: auto;
  font-size: 12px;
  color: #c0c4cc;
}

.review-content {
  margin: 0 0 8px;
  color: #606266;
  line-height: 1.6;
}

.review-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.reply-box {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.replies {
  margin-top: 10px;
  padding: 10px 12px;
  background: #f7f8fa;
  border-radius: 4px;
}

.reply-item {
  font-size: 13px;
  color: #606266;
  line-height: 1.8;
}

.reply-user {
  color: #409eff;
}

.review-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
