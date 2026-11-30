<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCart, removeCart } from '../../api/course'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const list = ref([])

async function load() {
  loading.value = true
  try {
    list.value = (await getCart()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function handleRemove(course) {
  try {
    await removeCart(course.id)
    ElMessage.success('已移出购物车')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function toOrder(course) {
  router.push(`/trade/order/${course.id}`)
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
    <h2>购物车</h2>

    <el-empty v-if="!loading && list.length === 0" description="购物车还是空的，去课程列表看看吧">
      <el-button type="primary" @click="router.push('/course')">去选课</el-button>
    </el-empty>

    <el-card v-for="course in list" :key="course.id" shadow="never" class="row">
      <div class="cover" @click="toDetail(course)">
        <el-image v-if="course.cover" :src="course.cover" fit="cover" class="cover-img" />
        <span v-else class="cover-text">{{ course.name?.slice(0, 1) || '课' }}</span>
      </div>
      <div class="info">
        <div class="name" @click="toDetail(course)">{{ course.name }}</div>
        <div class="meta">{{ course.studentCount || 0 }} 人在学</div>
      </div>
      <div class="price">{{ formatPrice(course.price, course.isFree) }}</div>
      <div class="actions">
        <el-button type="danger" size="small" @click="toOrder(course)">去结算</el-button>
        <el-button size="small" @click="handleRemove(course)">移除</el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  max-width: 960px;
}

.row {
  margin-bottom: 12px;
}

.row :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 16px;
}

.cover {
  width: 128px;
  height: 72px;
  border-radius: 4px;
  overflow: hidden;
  background: #f0f2f5;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

.cover-img {
  width: 100%;
  height: 100%;
}

.cover-text {
  font-size: 28px;
  color: #c0c4cc;
}

.info {
  flex: 1;
  min-width: 0;
}

.name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}

.price {
  width: 110px;
  color: #f56c6c;
  font-weight: 600;
}

.actions {
  display: flex;
  gap: 8px;
}
</style>
