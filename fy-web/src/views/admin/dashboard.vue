<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../../stores/user'
import { getAdminStats } from '../../api/admin'

const router = useRouter()
const userStore = useUserStore()

const stats = ref([
  { label: '用户总数', value: 0, icon: '👥', color: '#409eff', to: '/admin/users' },
  { label: '课程总数', value: 0, icon: '📚', color: '#67c23a', to: '/admin/courses' },
  { label: '订单总数', value: 0, icon: '🧾', color: '#e6a23c', to: '/admin/orders' },
  { label: '已支付金额', value: '¥0.00', icon: '💰', color: '#f56c6c', to: '/admin/orders' },
  { label: '待支付订单', value: 0, icon: '⏳', color: '#909399', to: '/admin/orders' },
  { label: '退款中订单', value: 0, icon: '↩️', color: '#b37feb', to: '/admin/orders' },
])

async function loadStats() {
  try {
    const data = await getAdminStats()
    stats.value[0].value = data?.userCount ?? 0
    stats.value[1].value = data?.courseCount ?? 0
    stats.value[2].value = data?.orderCount ?? 0
    // 后端金额单位为分，展示时转成元
    stats.value[3].value = '¥' + (((data?.paidAmount) ?? 0) / 100).toFixed(2)
    stats.value[4].value = data?.pendingPayCount ?? 0
    stats.value[5].value = data?.refundingCount ?? 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function go(to) {
  if (to) router.push(to)
}

onMounted(loadStats)
</script>

<template>
  <div class="admin-dashboard">
    <div class="welcome">
      <h2>欢迎回来，{{ userStore.nickname }}</h2>
      <p class="sub">这里是超级管理员控制台，可管理全平台用户、课程与角色权限。</p>
    </div>

    <el-row :gutter="16">
      <el-col v-for="item in stats" :key="item.label" :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" :body-style="{ padding: '20px' }" @click="go(item.to)">
          <div class="stat-icon" :style="{ background: item.color }">{{ item.icon }}</div>
          <div class="stat-body">
            <div class="stat-value">{{ item.value }}</div>
            <div class="stat-label">{{ item.label }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="quick-card">
      <template #header>快捷入口</template>
      <div class="quick-actions">
        <el-button type="primary" @click="router.push('/admin/users')">用户管理</el-button>
        <el-button type="success" @click="router.push('/admin/courses')">课程管理</el-button>
        <el-button type="warning" @click="router.push('/admin/orders')">订单管理</el-button>
        <el-button @click="router.push('/ops/teacher-applies')">讲师入驻审核</el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.admin-dashboard {
  max-width: 1100px;
}

.welcome {
  margin-bottom: 20px;
}

.welcome h2 {
  margin: 0 0 6px;
  font-size: 22px;
}

.sub {
  margin: 0;
  font-size: 13px;
  color: #909399;
}

.stat-card {
  margin-bottom: 16px;
  cursor: pointer;
  display: flex;
  align-items: center;
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 14px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  color: #fff;
  flex-shrink: 0;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  color: #303133;
  line-height: 1.2;
}

.stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.quick-card {
  margin-top: 4px;
}

.quick-actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
</style>
