<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getFavorites, toggleFavorite } from '../../api/course'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const list = ref([])

async function load() {
  loading.value = true
  try {
    list.value = (await getFavorites()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function handleCancel(course) {
  try {
    await toggleFavorite(course.id)
    ElMessage.success('已取消收藏')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function toDetail(course) {
  router.push(`/course/${course.id}`)
}

function formatPrice(price, isFree) {
  if (isFree === 1 || !price) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page">
    <h2>我的收藏</h2>

    <el-empty v-if="!loading && list.length === 0" description="还没有收藏的课程">
      <el-button type="primary" @click="router.push('/course')">去逛逛</el-button>
    </el-empty>

    <el-row :gutter="16">
      <el-col v-for="course in list" :key="course.id" :xs="24" :sm="12" :md="8" :lg="6">
        <el-card shadow="hover" class="card" @click="toDetail(course)">
          <div class="cover">
            <el-image v-if="course.cover" :src="course.cover" fit="cover" class="cover-img" />
            <span v-else class="cover-text">{{ course.name?.slice(0, 1) || '课' }}</span>
          </div>
          <div class="name">{{ course.name }}</div>
          <div class="bottom">
            <span class="price">{{ formatPrice(course.price, course.isFree) }}</span>
            <el-button link type="danger" size="small" @click.stop="handleCancel(course)">
              取消收藏
            </el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.page {
  max-width: 1100px;
}

.card {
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
  margin-bottom: 10px;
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
  margin-bottom: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.price {
  color: #f56c6c;
  font-weight: 600;
}
</style>
