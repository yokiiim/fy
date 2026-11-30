<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getExamQuestions, submitExam, getLatestExamRecord } from '../../api/exam'
import { issueCertificate } from '../../api/certificate'
import { getCourseDetail } from '../../api/course'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const courseId = route.params.courseId

const loading = ref(true)
const submitting = ref(false)
const questions = ref([])
const answers = ref({})
const result = ref(null)
const latest = ref(null)
const courseName = ref('')

const typeText = { 1: '单选题', 2: '多选题', 3: '判断题' }

async function load() {
  loading.value = true
  try {
    const [detail, list, last] = await Promise.all([
      getCourseDetail(courseId).catch(() => null),
      getExamQuestions(courseId, 10),
      getLatestExamRecord(courseId).catch(() => null),
    ])
    courseName.value = detail?.course?.name || ''
    questions.value = (list || []).map(q => ({ ...q, options: parseOptions(q) }))
    latest.value = last
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

// 解析选项：单选/多选从 content 拆出 A/B/C/D，判断题为"正确/错误"
function parseOptions(question) {
  if (question.type === 3) {
    return [
      { label: 'T', text: '正确' },
      { label: 'F', text: '错误' },
    ]
  }
  const content = question.content || ''
  return content
    .split(/\s+(?=[A-Z]\.)/)
    .map(segment => {
      const m = segment.match(/^([A-Z])\.\s*(.*)$/)
      return m ? { label: m[1], text: m[2].trim() } : null
    })
    .filter(Boolean)
}

async function handleSubmit() {
  const unanswered = questions.value.filter(q => {
    const answer = answers.value[q.id]
    return answer == null || answer === '' || (Array.isArray(answer) && answer.length === 0)
  })
  if (unanswered.length > 0) {
    ElMessage.warning(`还有 ${unanswered.length} 道题未作答`)
    return
  }

  try {
    await ElMessageBox.confirm('交卷后将立即判分，确认提交吗？', '交卷确认', {
      confirmButtonText: '确认交卷',
      cancelButtonText: '再检查一下',
      type: 'warning',
    })
  } catch {
    return
  }

  submitting.value = true
  try {
    const payload = {}
    questions.value.forEach(q => {
      const answer = answers.value[q.id]
      // 多选排序后拼成字符串，如 AC
      payload[q.id] = Array.isArray(answer) ? answer.slice().sort().join('') : String(answer)
    })
    result.value = await submitExam(courseId, payload)
    ElMessage.success(result.value.passed === 1 ? '恭喜，考试通过！' : '考试完成，未达到及格线')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function retry() {
  result.value = null
  answers.value = {}
  load()
}

// 领取结业证书：考试通过后可领，重复领取返回已有证书
const issuing = ref(false)

async function claimCertificate() {
  issuing.value = true
  try {
    await issueCertificate(courseId)
    ElMessage.success('证书已生成')
    router.push('/certificates')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    issuing.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="exam-page">
    <div class="exam-header">
      <div>
        <h2 class="title">{{ courseName || '结业考试' }}</h2>
        <p class="sub">
          共 {{ questions.length }} 题，得分达到总分 60% 即通过
          <template v-if="latest">
            · 上次成绩：{{ latest.score }} 分（{{ latest.passed === 1 ? '已通过' : '未通过' }}）
          </template>
        </p>
      </div>
      <el-button @click="router.back()">返回</el-button>
    </div>

    <!-- 考试结果 -->
    <el-card v-if="result" shadow="never" class="result-card">
      <div class="result-score">{{ result.score }}<span class="result-total">/ {{ result.totalScore }} 分</span></div>
      <el-tag :type="result.passed === 1 ? 'success' : 'danger'" size="large">
        {{ result.passed === 1 ? '考试通过' : '未通过' }}
      </el-tag>
      <p class="result-detail">
        答对 {{ result.correctCount }} / {{ result.totalCount }} 题
      </p>
      <div class="result-actions">
        <el-button
          v-if="result.passed === 1"
          type="success"
          :loading="issuing"
          @click="claimCertificate"
        >
          领取结业证书
        </el-button>
        <el-button type="primary" @click="retry">再考一次</el-button>
        <el-button @click="router.push('/learning')">我的课表</el-button>
      </div>
    </el-card>

    <!-- 答题区 -->
    <template v-else>
      <el-empty v-if="!loading && questions.length === 0" description="该课程暂无考试题目" />

      <el-card
        v-for="(question, index) in questions"
        :key="question.id"
        shadow="never"
        class="question-card"
      >
        <div class="question-title">
          <span class="question-index">{{ index + 1 }}.</span>
          <span>{{ question.title }}</span>
          <el-tag size="small" type="info" class="question-type">
            {{ typeText[question.type] || '题目' }}
          </el-tag>
        </div>

        <!-- 单选 / 判断 -->
        <el-radio-group
          v-if="question.type === 1 || question.type === 3"
          v-model="answers[question.id]"
          class="option-group"
        >
          <el-radio v-for="option in question.options" :key="option.label" :value="option.label">
            {{ option.label }}. {{ option.text }}
          </el-radio>
        </el-radio-group>

        <!-- 多选 -->
        <el-checkbox-group
          v-else-if="question.type === 2"
          v-model="answers[question.id]"
          class="option-group"
        >
          <el-checkbox v-for="option in question.options" :key="option.label" :value="option.label">
            {{ option.label }}. {{ option.text }}
          </el-checkbox>
        </el-checkbox-group>
      </el-card>

      <div v-if="questions.length > 0" class="submit-bar">
        <el-button type="primary" size="large" :loading="submitting" @click="handleSubmit">
          交卷
        </el-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.exam-page {
  max-width: 880px;
}

.exam-header {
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
  margin: 0;
  font-size: 13px;
  color: #909399;
}

.question-card {
  margin-bottom: 16px;
}

.question-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  color: #303133;
  margin-bottom: 14px;
  line-height: 1.6;
}

.question-index {
  font-weight: 600;
}

.question-type {
  margin-left: auto;
  flex-shrink: 0;
}

.option-group {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-left: 4px;
}

.submit-bar {
  display: flex;
  justify-content: center;
  padding: 8px 0 24px;
}

.result-card {
  text-align: center;
  padding: 24px 0;
}

.result-score {
  font-size: 48px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 12px;
}

.result-total {
  font-size: 16px;
  color: #909399;
  margin-left: 6px;
}

.result-detail {
  color: #606266;
  margin: 16px 0 20px;
}

.result-actions {
  display: flex;
  justify-content: center;
  gap: 12px;
}
</style>
