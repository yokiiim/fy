<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getMyOrders, payOrder } from '../../api/trade'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()

const list = ref([])
const loading = ref(false)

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
    list.value = (await getMyOrders()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function handlePay(row) {
  try {
    await ElMessageBox.confirm(
      `确认支付 ¥${(row.realAmount / 100).toFixed(2)} 吗？`,
      '模拟支付',
      { confirmButtonText: '确认支付', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  try {
    await payOrder(row.id)
    ElMessage.success('支付成功，课表已生成')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function yuan(fen) {
  return `¥${((fen || 0) / 100).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <h2>我的订单</h2>

    <el-empty v-if="!loading && list.length === 0" description="暂无订单" />

    <el-table v-else :data="list" border>
      <el-table-column prop="id" label="订单号" min-width="200" />
      <el-table-column label="课程" min-width="180">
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
      <el-table-column label="金额" width="120">
        <template #default="{ row }">{{ yuan(row.realAmount) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusMap[row.status]?.type || 'info'" size="small">
            {{ statusMap[row.status]?.text || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="180" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 1"
            type="success"
            size="small"
            @click="handlePay(row)"
          >
            去支付
          </el-button>
          <el-button v-if="row.status === 2" size="small" @click="router.push('/learning')">
            去学习
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>
