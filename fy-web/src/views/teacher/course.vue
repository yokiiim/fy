<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createHomework,
  getHomeworkSubmissions,
  reviewSubmission,
  getStudentProgress,
  getExamAnalysis,
  createSession,
  getSessionEnrolls,
} from '../../api/teacher'
import { getHomeworkList } from '../../api/homework'
import { getCourseDetail, getCourseSessions } from '../../api/course'

const route = useRoute()
const router = useRouter()
const courseId = route.params.courseId

const courseName = ref('')
const courseMode = ref(null)
const activeTab = ref('homework')

// ===== 线下场次 =====
const sessions = ref([])
const sessionsLoading = ref(false)
const createSessionVisible = ref(false)
const creatingSession = ref(false)
const sessionForm = ref({ title: '', address: '', startTime: '', endTime: '', capacity: 20 })

const enrollVisible = ref(false)
const enrollLoading = ref(false)
const enrollList = ref([])
const activeSession = ref(null)

// ===== 作业管理 =====
const homeworkLoading = ref(false)
const homeworks = ref([])
const createVisible = ref(false)
const creating = ref(false)
const homeworkForm = ref({ title: '', content: '', deadline: '' })

// 提交列表
const submissionsVisible = ref(false)
const submissionsLoading = ref(false)
const submissions = ref([])
const activeHomework = ref(null)

// 批改
const reviewVisible = ref(false)
const reviewing = ref(false)
const reviewForm = ref({ id: null, score: 90, comment: '' })

// ===== 学习进度 =====
const progressLoading = ref(false)
const progressList = ref([])

// ===== 成绩分析 =====
const analysisLoading = ref(false)
const analysis = ref({})

async function loadCourse() {
  try {
    const detail = await getCourseDetail(courseId)
    courseName.value = detail?.course?.name || ''
    courseMode.value = detail?.course?.courseMode ?? null
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

async function loadSessions() {
  sessionsLoading.value = true
  try {
    sessions.value = (await getCourseSessions(courseId)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    sessionsLoading.value = false
  }
}

function openCreateSession() {
  sessionForm.value = { title: '', address: '', startTime: '', endTime: '', capacity: 20 }
  createSessionVisible.value = true
}

async function handleCreateSession() {
  if (!sessionForm.value.title.trim()) {
    ElMessage.warning('请输入场次名称')
    return
  }
  if (!sessionForm.value.startTime) {
    ElMessage.warning('请选择开始时间')
    return
  }
  creatingSession.value = true
  try {
    await createSession({
      courseId: Number(courseId),
      title: sessionForm.value.title.trim(),
      address: sessionForm.value.address.trim(),
      startTime: sessionForm.value.startTime,
      endTime: sessionForm.value.endTime || null,
      capacity: sessionForm.value.capacity || 0,
    })
    ElMessage.success('场次创建成功')
    createSessionVisible.value = false
    loadSessions()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    creatingSession.value = false
  }
}

async function openEnrolls(session) {
  activeSession.value = session
  enrollVisible.value = true
  enrollLoading.value = true
  enrollList.value = []
  try {
    enrollList.value = (await getSessionEnrolls(session.id)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    enrollLoading.value = false
  }
}

function sessionStatusText(status) {
  return { 1: '报名中', 2: '已满员', 3: '已结束' }[status] || '未知'
}

async function loadHomework() {
  homeworkLoading.value = true
  try {
    homeworks.value = (await getHomeworkList(courseId)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    homeworkLoading.value = false
  }
}

async function loadProgress() {
  progressLoading.value = true
  try {
    progressList.value = (await getStudentProgress(courseId)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    progressLoading.value = false
  }
}

async function loadAnalysis() {
  analysisLoading.value = true
  try {
    analysis.value = (await getExamAnalysis(courseId)) || {}
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    analysisLoading.value = false
  }
}

function handleTabChange(name) {
  if (name === 'progress' && progressList.value.length === 0) loadProgress()
  if (name === 'analysis' && !analysis.value.courseId) loadAnalysis()
  if (name === 'sessions' && sessions.value.length === 0) loadSessions()
}

function openCreate() {
  homeworkForm.value = { title: '', content: '', deadline: '' }
  createVisible.value = true
}

async function handleCreate() {
  if (!homeworkForm.value.title.trim()) {
    ElMessage.warning('请输入作业标题')
    return
  }
  creating.value = true
  try {
    await createHomework({
      courseId: Number(courseId),
      title: homeworkForm.value.title.trim(),
      content: homeworkForm.value.content.trim(),
      deadline: homeworkForm.value.deadline || null,
    })
    ElMessage.success('作业已布置')
    createVisible.value = false
    loadHomework()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    creating.value = false
  }
}

async function openSubmissions(homework) {
  activeHomework.value = homework
  submissionsVisible.value = true
  submissionsLoading.value = true
  submissions.value = []
  try {
    submissions.value = (await getHomeworkSubmissions(homework.id)) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submissionsLoading.value = false
  }
}

function openReview(row) {
  reviewForm.value = { id: row.id, score: row.score ?? 90, comment: row.comment || '' }
  reviewVisible.value = true
}

async function handleReview() {
  reviewing.value = true
  try {
    await reviewSubmission(reviewForm.value.id, {
      score: reviewForm.value.score,
      comment: reviewForm.value.comment,
    })
    ElMessage.success('批改完成，已通知学员')
    reviewVisible.value = false
    if (activeHomework.value) {
      submissions.value = (await getHomeworkSubmissions(activeHomework.value.id)) || []
    }
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    reviewing.value = false
  }
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(() => {
  loadCourse()
  loadHomework()
})
</script>

<template>
  <div class="workbench">
    <div class="page-header">
      <div>
        <h2 class="title">{{ courseName || '课程工作台' }}</h2>
        <span class="sub">作业布置与批改、学员进度、成绩分析</span>
      </div>
      <el-button @click="router.push('/teacher')">返回课程列表</el-button>
    </div>

    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- 作业管理 -->
      <el-tab-pane label="作业管理" name="homework">
        <div class="toolbar">
          <el-button type="primary" @click="openCreate">布置作业</el-button>
        </div>

        <div v-loading="homeworkLoading">
          <el-empty v-if="!homeworkLoading && homeworks.length === 0" description="还没有布置作业" />

          <el-card v-for="homework in homeworks" :key="homework.id" shadow="never" class="hw-card">
            <div class="hw-head">
              <span class="hw-title">{{ homework.title }}</span>
              <span class="hw-deadline">
                截止：{{ formatTime(homework.deadline) || '不限' }}
              </span>
              <el-button size="small" @click="openSubmissions(homework)">查看提交</el-button>
            </div>
            <p class="hw-content">{{ homework.content }}</p>
          </el-card>
        </div>
      </el-tab-pane>

      <!-- 线下场次 -->
      <el-tab-pane v-if="courseMode === 2" label="线下场次" name="sessions">
        <div class="toolbar">
          <el-button type="primary" @click="openCreateSession">新增场次</el-button>
        </div>

        <div v-loading="sessionsLoading">
          <el-table :data="sessions" border>
            <el-table-column prop="title" label="场次名称" min-width="140" />
            <el-table-column prop="address" label="上课地址" min-width="180" show-overflow-tooltip />
            <el-table-column label="开始时间" width="170">
              <template #default="{ row }">{{ formatTime(row.startTime) }}</template>
            </el-table-column>
            <el-table-column label="报名人数" width="120">
              <template #default="{ row }">
                {{ row.enrolled || 0 }} / {{ row.capacity || '不限' }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="row.status === 1 ? 'success' : row.status === 2 ? 'warning' : 'info'"
                >
                  {{ sessionStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button link type="primary" @click="openEnrolls(row)">报名名单</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!sessionsLoading && sessions.length === 0" description="还没有创建场次" />
        </div>
      </el-tab-pane>

      <!-- 学习进度 -->
      <el-tab-pane label="学习进度" name="progress">
        <div v-loading="progressLoading">
          <el-table :data="progressList" border>
            <el-table-column prop="userId" label="学员ID" width="100" />
            <el-table-column prop="nickname" label="昵称" min-width="140" />
            <el-table-column prop="totalSection" label="总节数" width="100" />
            <el-table-column prop="learnedSection" label="已学节数" width="110" />
            <el-table-column label="学习进度" min-width="200">
              <template #default="{ row }">
                <el-progress :percentage="row.progressPercent || 0" :stroke-width="10" />
              </template>
            </el-table-column>
          </el-table>
          <el-empty
            v-if="!progressLoading && progressList.length === 0"
            description="暂无学员学习数据"
          />
        </div>
      </el-tab-pane>

      <!-- 成绩分析 -->
      <el-tab-pane label="成绩分析" name="analysis">
        <div v-loading="analysisLoading" class="analysis">
          <el-row :gutter="16">
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.studentCount || 0 }}</div>
                <div class="stat-label">考试人次</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.avgScore || 0 }}</div>
                <div class="stat-label">平均分</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.passRate || 0 }}%</div>
                <div class="stat-label">及格率</div>
              </el-card>
            </el-col>
          </el-row>
          <el-row :gutter="16" class="stat-row">
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.maxScore || 0 }}</div>
                <div class="stat-label">最高分</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.minScore || 0 }}</div>
                <div class="stat-label">最低分</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="never" class="stat-card">
                <div class="stat-value">{{ analysis.passCount || 0 }}</div>
                <div class="stat-label">及格人次</div>
              </el-card>
            </el-col>
          </el-row>
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 布置作业 -->
    <el-dialog v-model="createVisible" title="布置作业" width="560px">
      <el-form label-width="80px">
        <el-form-item label="标题" required>
          <el-input v-model="homeworkForm.title" maxlength="100" placeholder="例如：第一章作业" />
        </el-form-item>
        <el-form-item label="要求">
          <el-input
            v-model="homeworkForm.content"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
            placeholder="请描述作业要求"
          />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker
            v-model="homeworkForm.deadline"
            type="datetime"
            placeholder="不填表示不限"
            value-format="YYYY-MM-DD HH:mm:ss"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreate">布置</el-button>
      </template>
    </el-dialog>

    <!-- 提交列表 -->
    <el-dialog
      v-model="submissionsVisible"
      :title="`${activeHomework?.title || ''} · 提交列表`"
      width="760px"
    >
      <div v-loading="submissionsLoading">
        <el-table :data="submissions" border>
          <el-table-column prop="userId" label="学员ID" width="90" />
          <el-table-column prop="content" label="提交内容" min-width="200" show-overflow-tooltip />
          <el-table-column label="提交时间" width="170">
            <template #default="{ row }">{{ formatTime(row.submitTime) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'warning'" size="small">
                {{ row.status === 1 ? '已批改' : '待批改' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="得分" width="80">
            <template #default="{ row }">{{ row.score ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button link type="primary" @click="openReview(row)">批改</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!submissionsLoading && submissions.length === 0" description="暂无学员提交" />
      </div>
    </el-dialog>

    <!-- 批改 -->
    <el-dialog v-model="reviewVisible" title="批改作业" width="420px">
      <el-form label-width="70px">
        <el-form-item label="得分">
          <el-input-number v-model="reviewForm.score" :min="0" :max="100" />
        </el-form-item>
        <el-form-item label="评语">
          <el-input
            v-model="reviewForm.comment"
            type="textarea"
            :rows="3"
            maxlength="300"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="reviewing" @click="handleReview">提交批改</el-button>
      </template>
    </el-dialog>

    <!-- 新增场次 -->
    <el-dialog v-model="createSessionVisible" title="新增线下场次" width="520px">
      <el-form label-width="80px">
        <el-form-item label="场次名称" required>
          <el-input v-model="sessionForm.title" maxlength="50" placeholder="例如：第 1 期 / 周六班" />
        </el-form-item>
        <el-form-item label="上课地址">
          <el-input v-model="sessionForm.address" maxlength="100" placeholder="线下上课地点" />
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker
            v-model="sessionForm.startTime"
            type="datetime"
            placeholder="选择开始时间"
            value-format="YYYY-MM-DDTHH:mm:ss"
          />
        </el-form-item>
        <el-form-item label="结束时间">
          <el-date-picker
            v-model="sessionForm.endTime"
            type="datetime"
            placeholder="可不填"
            value-format="YYYY-MM-DDTHH:mm:ss"
          />
        </el-form-item>
        <el-form-item label="人数上限">
          <el-input-number v-model="sessionForm.capacity" :min="0" :max="500" />
          <span class="form-tip">0 表示不限</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createSessionVisible = false">取消</el-button>
        <el-button type="primary" :loading="creatingSession" @click="handleCreateSession">
          创建
        </el-button>
      </template>
    </el-dialog>

    <!-- 报名名单 -->
    <el-dialog
      v-model="enrollVisible"
      :title="`${activeSession?.title || ''} · 报名名单`"
      width="520px"
    >
      <div v-loading="enrollLoading">
        <el-table :data="enrollList" border>
          <el-table-column prop="userId" label="学员ID" width="100" />
          <el-table-column prop="nickname" label="昵称" min-width="140" />
          <el-table-column label="报名时间" min-width="170">
            <template #default="{ row }">{{ formatTime(row.enrollTime) }}</template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!enrollLoading && enrollList.length === 0" description="暂无学员报名" />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.workbench {
  max-width: 1000px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.title {
  margin: 0 0 6px;
  font-size: 20px;
}

.sub {
  font-size: 13px;
  color: #909399;
}

.toolbar {
  margin-bottom: 14px;
}

.form-tip {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}

.hw-card {
  margin-bottom: 12px;
}

.hw-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.hw-title {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.hw-deadline {
  margin-left: auto;
  font-size: 12px;
  color: #909399;
}

.hw-content {
  margin: 0;
  font-size: 13px;
  color: #606266;
  line-height: 1.7;
  white-space: pre-wrap;
}

.stat-card {
  text-align: center;
  margin-bottom: 16px;
}

.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: #303133;
}

.stat-label {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.stat-row {
  margin-top: 8px;
}
</style>
