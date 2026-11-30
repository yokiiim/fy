<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { getCoursePage } from '../../api/course'

const router = useRouter()
const route = useRoute()

const list = ref([])
const total = ref(0)
const loading = ref(false)

const query = ref({
  pageNum: 1,
  pageSize: 8,
  keyword: '',
})

// 当前选中的分类名称（仅用于展示筛选标签）
const categoryName = ref('')

// 把地址栏上的分类参数同步到查询条件
function applyRouteQuery() {
  const q = route.query
  query.value.firstCateId = q.firstCateId ? Number(q.firstCateId) : undefined
  query.value.secondCateId = q.secondCateId ? Number(q.secondCateId) : undefined
  query.value.thirdCateId = q.thirdCateId ? Number(q.thirdCateId) : undefined
  categoryName.value = q.categoryName || ''
  query.value.pageNum = 1
}

// 清除分类筛选
function clearCategory() {
  router.push('/course')
}

async function load() {
  loading.value = true
  try {
    const page = await getCoursePage(query.value)
    list.value = page.records || []
    total.value = page.total || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.value.pageNum = 1
  load()
}

function handlePageChange(page) {
  query.value.pageNum = page
  load()
}

function toDetail(id) {
  router.push(`/course/${id}`)
}

// 价格（分）转展示文案
function formatPrice(price, isFree) {
  if (isFree === 1 || price === 0 || price == null) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

// 授课方式映射
const modeText = { 1: '线上', 2: '线下' }

onMounted(() => {
  applyRouteQuery()
  load()
})

// 从顶部菜单切换分类时地址栏参数会变化，需重新查询
watch(
  () => route.query,
  () => {
    applyRouteQuery()
    load()
  }
)
</script>

<template>
  <div>
    <div class="toolbar">
      <el-tag v-if="categoryName" closable type="primary" @close="clearCategory">
        分类：{{ categoryName }}
      </el-tag>
      <el-input
        v-model="query.keyword"
        placeholder="输入课程名称搜索"
        clearable
        class="search"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">搜索</el-button>
    </div>

    <el-row v-loading="loading" :gutter="16">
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
          <div class="tags">
            <el-tag size="small" type="info">{{ modeText[course.courseMode] || '线上' }}</el-tag>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-empty v-if="!loading && list.length === 0" description="暂无课程" />

    <div class="pagination">
      <el-pagination
        background
        layout="prev, pager, next, total"
        :total="total"
        :page-size="query.pageSize"
        :current-page="query.pageNum"
        @current-change="handlePageChange"
      />
    </div>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}

.search {
  width: 280px;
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
  margin-bottom: 8px;
}

.price {
  color: #f56c6c;
  font-weight: 600;
}

.count {
  font-size: 12px;
  color: #909399;
}

.pagination {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
}
</style>
