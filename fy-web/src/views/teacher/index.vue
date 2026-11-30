<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getTeacherCourses } from '../../api/teacher'

const router = useRouter()

const loading = ref(true)
const courses = ref([])

const statusText = { 1: '待上架', 2: '已上架', 3: '已下架', 4: '已完结' }
const statusTag = { 1: 'info', 2: 'success', 3: 'warning', 4: 'info' }

async function load() {
  loading.value = true
  try {
    courses.value = (await getTeacherCourses()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function formatPrice(price, isFree) {
  if (isFree === 1 || !price) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="teacher-page">
    <div class="page-header">
      <div>
        <h2 class="title">讲师中心</h2>
        <span class="sub">我的课程与教学工作台</span>
      </div>
      <el-button @click="router.push('/teacher/students')">我的学员</el-button>
    </div>

    <el-empty v-if="!loading && courses.length === 0" description="暂无讲师课程，请确认账号已绑定讲师身份" />

    <el-row :gutter="16">
      <el-col v-for="course in courses" :key="course.id" :xs="24" :sm="12" :md="8">
        <el-card shadow="hover" class="course-card">
          <div class="course-head">
            <span class="course-name">{{ course.name }}</span>
            <el-tag size="small" :type="statusTag[course.status] || 'info'">
              {{ statusText[course.status] || '未知' }}
            </el-tag>
          </div>
          <div class="course-meta">
            <span>{{ formatPrice(course.price, course.isFree) }}</span>
            <span>学习人数 {{ course.learningNum || 0 }}</span>
          </div>
          <el-button type="primary" plain size="small" @click="router.push(`/teacher/course/${course.id}`)">
            进入工作台
          </el-button>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.teacher-page {
  max-width: 1000px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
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

.course-card {
  margin-bottom: 16px;
}

.course-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.course-name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.course-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: #909399;
  margin-bottom: 14px;
}
</style>
