<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getAdminCourses, updateAdminCourseStatus } from '../../api/admin'

const loading = ref(true)
const courses = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref(-1)

const statusText = { 1: '待上架', 2: '已上架', 3: '已下架', 4: '已完结' }
const statusTag = { 1: 'info', 2: 'success', 3: 'warning', 4: '' }
const modeText = { 1: '线上', 2: '线下' }
const typeText = { 1: '直播课', 2: '录播课' }

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize }
    // -1 表示全部，不传状态条件
    if (status.value >= 0) params.status = status.value
    const result = await getAdminCourses(params)
    courses.value = result?.records || []
    total.value = result?.total || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function handleFilter() {
  page.value = 1
  load()
}

async function changeStatus(course, nextStatus) {
  const actionText = {
    1: '设为待上架',
    2: '上架',
    3: '下架',
    4: '标记完结',
  }[nextStatus]
  try {
    await ElMessageBox.confirm(`确认将《${course.name}》${actionText}吗？`, '状态变更', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await updateAdminCourseStatus(course.id, nextStatus)
    ElMessage.success(`已${actionText}`)
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function formatPrice(price, isFree) {
  if (isFree === 1 || !price) return '免费'
  return `¥${(price / 100).toFixed(2)}`
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : '-'
}

function handlePage(value) {
  page.value = value
  load()
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-header">
      <div>
        <h2 class="title">课程管理（超管）</h2>
        <span class="sub">查看全平台课程，管理上架、下架与完结状态</span>
      </div>
    </div>

    <el-card shadow="never">
      <el-radio-group v-model="status" class="filter" @change="handleFilter">
        <el-radio-button :value="-1">全部</el-radio-button>
        <el-radio-button :value="1">待上架</el-radio-button>
        <el-radio-button :value="2">已上架</el-radio-button>
        <el-radio-button :value="3">已下架</el-radio-button>
        <el-radio-button :value="4">已完结</el-radio-button>
      </el-radio-group>

      <el-table v-loading="loading" :data="courses" border>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="name" label="课程名称" min-width="220" show-overflow-tooltip />
        <el-table-column label="价格" width="100">
          <template #default="{ row }">{{ formatPrice(row.price, row.isFree) }}</template>
        </el-table-column>
        <el-table-column label="授课方式" width="130">
          <template #default="{ row }">
            {{ modeText[row.courseMode] || '-' }} / {{ typeText[row.courseType] || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="studentCount" label="学习人数" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag[row.status] || 'info'" size="small">
              {{ statusText[row.status] || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130">
          <template #default="{ row }">
            <el-dropdown trigger="click" @command="command => changeStatus(row, command)">
              <el-button size="small">修改状态 ▾</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item :command="2" :disabled="row.status === 2">上架</el-dropdown-item>
                  <el-dropdown-item :command="3" :disabled="row.status === 3">下架</el-dropdown-item>
                  <el-dropdown-item :command="4" :disabled="row.status === 4">标记完结</el-dropdown-item>
                  <el-dropdown-item :command="1" :disabled="row.status === 1">设为待上架</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && courses.length === 0" description="暂无课程" />

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="handlePage"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.admin-page {
  max-width: 1100px;
}

.page-header {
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

.filter {
  margin-bottom: 16px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
