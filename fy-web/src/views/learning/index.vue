<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getMyCourses } from '../../api/learning'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()

const list = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    list.value = (await getMyCourses()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function toDetail(courseId) {
  router.push(`/course/${courseId}`)
}

// 学习进度百分比
function percent(item) {
  if (!item.totalCount) return 0
  return Math.round((item.learnedCount / item.totalCount) * 100)
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <h2>我的课表</h2>

    <el-empty v-if="!loading && list.length === 0" description="暂无已购课程，去课程列表选购吧" />

    <el-row :gutter="16">
      <el-col v-for="item in list" :key="item.courseId" :xs="24" :sm="12" :md="8" :lg="6">
        <el-card class="course-card" shadow="hover" @click="toDetail(item.courseId)">
          <div class="cover">
            <el-image v-if="item.cover" :src="item.cover" fit="cover" class="cover-img" />
            <span v-else class="cover-text">{{ item.courseName?.slice(0, 1) || '课' }}</span>
          </div>
          <div class="name">{{ item.courseName }}</div>
          <div class="progress">
            <el-progress :percentage="percent(item)" :stroke-width="8" />
          </div>
          <div class="count">已学 {{ item.learnedCount }} / {{ item.totalCount }} 节</div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.course-card {
  margin-bottom: 16px;
  cursor: pointer;
}

.cover {
  height: 140px;
  border-radius: 4px;
  overflow: hidden;
  background: #f0f2f5;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12px;
}

.cover-img {
  width: 100%;
  height: 100%;
}

.cover-text {
  font-size: 40px;
  color: #c0c4cc;
}

.name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 10px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.progress {
  margin-bottom: 6px;
}

.count {
  font-size: 12px;
  color: #909399;
}
</style>
