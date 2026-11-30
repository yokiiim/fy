<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getHomeworkList, getMySubmissions, submitHomework } from '../../api/homework'
import { getCourseDetail } from '../../api/course'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const courseId = route.params.courseId

const loading = ref(true)
const courseName = ref('')
const homeworks = ref([])
const submissions = ref([])

const dialogVisible = ref(false)
const submitting = ref(false)
const activeHomework = ref(null)
const submitContent = ref('')

async function load() {
  loading.value = true
  try {
    const [detail, list, mine] = await Promise.all([
      getCourseDetail(courseId).catch(() => null),
      getHomeworkList(courseId),
      getMySubmissions(courseId),
    ])
    courseName.value = detail?.course?.name || ''
    submissions.value = mine || []
    homeworks.value = (list || []).map(item => ({
      ...item,
      submission: (mine || []).find(s => s.homeworkId === item.id) || null,
    }))
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function openSubmit(homework) {
  activeHomework.value = homework
  submitContent.value = homework.submission?.content || ''
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!submitContent.value.trim()) {
    ElMessage.warning('请输入作业内容')
    return
  }
  submitting.value = true
  try {
    await submitHomework(activeHomework.value.id, submitContent.value.trim())
    ElMessage.success('提交成功，等待老师批改')
    dialogVisible.value = false
    await load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function statusOf(homework) {
  if (!homework.submission) return { text: '未提交', type: 'info' }
  return homework.submission.status === 1
    ? { text: '已批改', type: 'success' }
    : { text: '待批改', type: 'warning' }
}

function isExpired(deadline) {
  return deadline ? new Date(String(deadline).replace('T', ' ')) < new Date() : false
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="homework-page">
    <div class="page-header">
      <div>
        <h2 class="title">{{ courseName || '课程' }} · 作业</h2>
        <span class="sub">完成作业后由老师批改，成绩和评语会在这里显示</span>
      </div>
      <el-button @click="router.back()">返回</el-button>
    </div>

    <el-empty v-if="!loading && homeworks.length === 0" description="该课程暂时没有布置作业" />

    <el-card v-for="homework in homeworks" :key="homework.id" shadow="never" class="homework-card">
      <div class="hw-head">
        <span class="hw-title">{{ homework.title }}</span>
        <el-tag :type="statusOf(homework).type" size="small">
          {{ statusOf(homework).text }}
        </el-tag>
        <el-tag v-if="isExpired(homework.deadline)" type="danger" size="small" effect="plain">
          已截止
        </el-tag>
        <span class="hw-deadline">截止：{{ formatTime(homework.deadline) || '不限' }}</span>
      </div>

      <p class="hw-content">{{ homework.content }}</p>

      <!-- 我的提交 -->
      <div v-if="homework.submission" class="my-submission">
        <div class="sub-label">
          我的提交（{{ formatTime(homework.submission.submitTime) }}）
        </div>
        <div class="sub-content">{{ homework.submission.content }}</div>

        <div v-if="homework.submission.status === 1" class="sub-review">
          <span class="review-score">得分：{{ homework.submission.score }}</span>
          <span class="review-comment">
            老师评语：{{ homework.submission.comment || '无' }}
          </span>
        </div>
      </div>

      <div class="hw-actions">
        <el-button type="primary" size="small" @click="openSubmit(homework)">
          {{ homework.submission ? '重新提交' : '提交作业' }}
        </el-button>
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="activeHomework?.title || '提交作业'" width="560px">
      <el-input
        v-model="submitContent"
        type="textarea"
        :rows="6"
        maxlength="2000"
        show-word-limit
        placeholder="请输入作业内容"
      />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.homework-page {
  max-width: 880px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 20px;
}

.title {
  margin: 0 0 6px;
  font-size: 20px;
}

.sub {
  font-size: 13px;
  color: #909399;
}

.homework-card {
  margin-bottom: 16px;
}

.hw-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.hw-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.hw-deadline {
  margin-left: auto;
  font-size: 12px;
  color: #909399;
}

.hw-content {
  margin: 0 0 12px;
  color: #606266;
  line-height: 1.7;
  white-space: pre-wrap;
}

.my-submission {
  background: #f7f8fa;
  border-radius: 4px;
  padding: 12px 14px;
  margin-bottom: 12px;
}

.sub-label {
  font-size: 12px;
  color: #909399;
  margin-bottom: 6px;
}

.sub-content {
  color: #303133;
  white-space: pre-wrap;
  line-height: 1.7;
}

.sub-review {
  display: flex;
  gap: 20px;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed #e4e7ed;
  font-size: 13px;
}

.review-score {
  color: #e6a23c;
  font-weight: 600;
}

.review-comment {
  color: #606266;
}

.hw-actions {
  display: flex;
  justify-content: flex-end;
}
</style>
