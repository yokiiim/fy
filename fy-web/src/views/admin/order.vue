<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getAdminOrders, closeAdminOrder, refundAdminOrder } from '../../api/admin'

const router = useRouter()
const loading = ref(true)
const orders = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref(-1)
const keyword = ref('')
const timeRange = ref([])

const detailVisible = ref(false)
const current = ref(null)

const statusMap = {
  1: { text: '待支付', type: 'warning' },
  2: { text: '已支付', type: 'success' },
  3: { text: '已关闭', type: 'info' },
  4: { text: '已完成', type: 'success' },
  5: { text: '已退款', type: 'info' },
  6: { text: '退款中', type: 'warning' },
}

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize }
    // -1 表示全部，不传状态条件
    if (status.value >= 0) params.status = status.value
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (timeRange.value && timeRange.value.length === 2) {
      params.startTime = timeRange.value[0]
      params.endTime = timeRange.value[1]
    }
    const result = await getAdminOrders(params)
    orders.value = result?.records || []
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

function handleReset() {
  status.value = -1
  keyword.value = ''
  timeRange.value = []
  page.value = 1
  load()
}

function openDetail(row) {
  current.value = row
  detailVisible.value = true
}

function handlePage(value) {
  page.value = value
  load()
}

async function handleClose(row) {
  try {
    await ElMessageBox.confirm(
      `确认关闭订单 ${row.id}？关闭后用户将无法继续支付。`,
      '关闭订单',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await closeAdminOrder(row.id)
    ElMessage.success('订单已关闭')
    detailVisible.value = false
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

async function handleRefund(row) {
  try {
    await ElMessageBox.confirm(
      `确认对订单 ${row.id} 退款 ${yuan(row.realAmount)}？退款后将回收该用户的课程学习权限。`,
      '退款确认',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await refundAdminOrder(row.id)
    ElMessage.success('退款成功')
    detailVisible.value = false
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function yuan(fen) {
  return `¥${((fen || 0) / 100).toFixed(2)}`
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : '-'
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-header">
      <div>
        <h2 class="title">订单管理（超管）</h2>
        <span class="sub">支持订单号/用户/手机号搜索、时间范围筛选、查看详情、关闭与退款</span>
      </div>
    </div>

    <el-card shadow="never">
      <div class="search-bar">
        <el-input
          v-model="keyword"
          placeholder="订单号 / 用户昵称 / 手机号"
          clearable
          style="width: 260px"
          @keyup.enter="handleFilter"
        />
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          start-placeholder="创建时间起"
          end-placeholder="创建时间止"
          value-format="YYYY-MM-DD HH:mm:ss"
          style="width: 380px"
        />
        <el-button type="primary" @click="handleFilter">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
      </div>

      <el-radio-group v-model="status" class="filter" @change="handleFilter">
        <el-radio-button :value="-1">全部</el-radio-button>
        <el-radio-button :value="1">待支付</el-radio-button>
        <el-radio-button :value="2">已支付</el-radio-button>
        <el-radio-button :value="3">已关闭</el-radio-button>
        <el-radio-button :value="4">已完成</el-radio-button>
        <el-radio-button :value="5">已退款</el-radio-button>
        <el-radio-button :value="6">退款中</el-radio-button>
      </el-radio-group>

      <el-table v-loading="loading" :data="orders" border>
        <el-table-column prop="id" label="订单号" min-width="190" show-overflow-tooltip />
        <el-table-column label="下单人" width="170">
          <template #default="{ row }">
            <div class="user-cell">
              <span>{{ row.userName || '用户' + row.userId }}</span>
              <span class="phone">{{ row.userPhone || '-' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="课程" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <el-link
              v-if="row.courseId"
              type="primary"
              @click="router.push(`/course/${row.courseId}`)"
            >
              {{ row.courseName || '查看课程' }}
            </el-link>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="110">
          <template #default="{ row }">{{ yuan(row.realAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag :type="statusMap[row.status]?.type || 'info'" size="small">
              {{ statusMap[row.status]?.text || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="warning"
              size="small"
              @click="handleClose(row)"
            >
              关闭
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="danger"
              size="small"
              @click="handleRefund(row)"
            >
              退款
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && orders.length === 0" description="暂无订单" />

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

    <el-dialog v-model="detailVisible" title="订单详情" width="720px">
      <el-descriptions v-if="current" :column="2" border size="small">
        <el-descriptions-item label="订单号">{{ current.id }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">
          <el-tag :type="statusMap[current.status]?.type || 'info'" size="small">
            {{ statusMap[current.status]?.text || '未知' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="下单人">
          {{ current.userName || '用户' + current.userId }}
        </el-descriptions-item>
        <el-descriptions-item label="手机号">{{ current.userPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="课程">{{ current.courseName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="课程 ID">{{ current.courseId ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="订单总额">{{ yuan(current.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="优惠金额">{{ yuan(current.discountAmount) }}</el-descriptions-item>
        <el-descriptions-item label="实付金额">{{ yuan(current.realAmount) }}</el-descriptions-item>
        <el-descriptions-item label="优惠券">{{ current.couponIds || '-' }}</el-descriptions-item>
        <el-descriptions-item label="支付渠道">{{ current.payChannel || '-' }}</el-descriptions-item>
        <el-descriptions-item label="支付时间">{{ formatTime(current.payTime) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatTime(current.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="关闭时间">{{ formatTime(current.closeTime) }}</el-descriptions-item>
        <el-descriptions-item label="完成时间">{{ formatTime(current.finishTime) }}</el-descriptions-item>
        <el-descriptions-item label="状态备注">{{ current.message || '-' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailVisible = false">关闭弹窗</el-button>
        <el-button
          v-if="current?.status === 1"
          type="warning"
          @click="handleClose(current)"
        >
          关闭订单
        </el-button>
        <el-button
          v-if="current?.status === 2"
          type="danger"
          @click="handleRefund(current)"
        >
          退款
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-page {
  max-width: 1200px;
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

.search-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.filter {
  margin-bottom: 16px;
}

.user-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.5;
}

.user-cell .phone {
  font-size: 12px;
  color: #909399;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
