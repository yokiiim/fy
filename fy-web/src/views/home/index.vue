<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getCoursePage } from '../../api/course'

const router = useRouter()

const loading = ref(false)
const list = ref([])

async function load() {
  loading.value = true
  try {
    const page = await getCoursePage({ pageNum: 1, pageSize: 8 })
    list.value = page.records || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function toDetail(id) {
  router.push(`/course/${id}`)
}

function formatPrice(price, isFree) {
  if (isFree === 1 || price === 0 || price == null) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div>
    <section class="banner">
      <h1 class="banner-title">学一门技能，开启你的副业</h1>
      <p class="banner-sub">精选实战课程，线上线下结合，学完即可上手</p>
      <el-button type="primary" size="large" @click="router.push('/course')">
        浏览全部课程
      </el-button>
    </section>

    <h2 class="section-title">热门课程</h2>
    <div v-loading="loading">
      <el-row :gutter="16">
        <el-col v-for="course in list" :key="course.id" :xs="24" :sm="12" :md="8" :lg="6">
          <el-card class="course-card" shadow="hover" @click="toDetail(course.id)">
            <div class="cover">
              <el-image v-if="course.cover" :src="course.cover" fit="cover" class="cover-img" />
              <span v-else class="cover-text">{{ course.name?.slice(0, 1) || '课' }}</span>
            </div>
            <div class="name">{{ course.name }}</div>
            <div class="meta">
              <span class="price">{{ formatPrice(course.price, course.isFree) }}</span>
              <span class="count">{{ course.studentCount || 0 }} 人在学</span>
            </div>
          </el-card>
        </el-col>
      </el-row>
      <el-empty v-if="!loading && list.length === 0" description="暂无课程" />
    </div>
  </div>
</template>

<style scoped>
.banner {
  background: linear-gradient(135deg, #409eff, #6c8cff);
  border-radius: 8px;
  padding: 56px 40px;
  color: #fff;
  margin-bottom: 32px;
}

.banner-title {
  margin: 0 0 12px;
  font-size: 30px;
}

.banner-sub {
  margin: 0 0 24px;
  font-size: 15px;
  opacity: 0.9;
}

.section-title {
  font-size: 20px;
  margin: 0 0 16px;
  color: #303133;
}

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
  margin-bottom: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.price {
  color: #f56c6c;
  font-weight: 600;
}

.count {
  font-size: 12px;
  color: #909399;
}
</style>
