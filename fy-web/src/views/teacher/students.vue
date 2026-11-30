<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getTeacherStudents } from '../../api/teacher'

const router = useRouter()

const loading = ref(true)
const students = ref([])

const roleText = { 0: '超级管理员', 1: '运营', 2: '学员', 3: '讲师' }

async function load() {
  loading.value = true
  try {
    students.value = (await getTeacherStudents()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function maskPhone(phone) {
  if (!phone || phone.length < 7) return phone || '-'
  return `${phone.slice(0, 3)}****${phone.slice(-4)}`
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(load)
</script>

<template>
  <div class="students-page">
    <div class="page-header">
      <div>
        <h2 class="title">我的学员</h2>
        <span class="sub">购买过我课程的学员，共 {{ students.length }} 人</span>
      </div>
      <el-button @click="router.push('/teacher')">返回讲师中心</el-button>
    </div>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="students" border>
        <el-table-column prop="id" label="用户ID" width="90" />
        <el-table-column prop="nickname" label="昵称" min-width="150" />
        <el-table-column label="手机号" width="150">
          <template #default="{ row }">{{ maskPhone(row.phone) }}</template>
        </el-table-column>
        <el-table-column label="角色" width="120">
          <template #default="{ row }">{{ roleText[row.role] || '未知' }}</template>
        </el-table-column>
        <el-table-column label="注册时间" min-width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && students.length === 0" description="暂无学员购买课程" />
    </el-card>
  </div>
</template>

<style scoped>
.students-page {
  max-width: 900px;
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
</style>
