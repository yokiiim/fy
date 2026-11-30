<script setup>
import { ref, onMounted, onUnmounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'
import { getUnreadCount } from '../api/message'
import { getServiceUnread } from '../api/ticket'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const unread = ref(0)
const serviceUnread = ref(0)
let serviceTimer = null

async function loadUnread() {
  try {
    unread.value = (await getUnreadCount()) || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 客服角标：待认领 + 等我回复，60 秒轮询（实时推送未做时的降级方案）
async function loadServiceUnread() {
  if (userStore.role !== 5 && userStore.role !== 0) return
  try {
    const data = await getServiceUnread()
    serviceUnread.value = data?.total || 0
  } catch (e) {
    // 静默失败，不打扰用户
  }
}

onMounted(() => {
  loadUnread()
  loadServiceUnread()
  serviceTimer = setInterval(loadServiceUnread, 60_000)
})

onUnmounted(() => {
  if (serviceTimer) clearInterval(serviceTimer)
})

// 切换页面时刷新未读数，保持右上角角标准确
watch(() => route.path, () => {
  loadUnread()
  loadServiceUnread()
})

function handleLogout() {
  userStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="logo" @click="router.push('/home')">副业培训平台</div>
      <el-menu :default-active="route.path" router>
        <el-menu-item index="/chat">AI 助手</el-menu-item>
        <el-menu-item index="/learning">我的课表</el-menu-item>
        <el-menu-item index="/trade/orders">我的订单</el-menu-item>
        <el-menu-item index="/cart">购物车</el-menu-item>
        <el-menu-item index="/favorites">我的收藏</el-menu-item>
        <el-menu-item index="/coupons">优惠中心</el-menu-item>
        <el-menu-item index="/certificates">我的证书</el-menu-item>
        <el-menu-item index="/messages">消息中心</el-menu-item>
        <el-menu-item index="/support">我的工单</el-menu-item>
        <el-menu-item v-if="userStore.role === 5 || userStore.role === 0" index="/service/workbench">
          <el-badge :value="serviceUnread" :hidden="serviceUnread === 0" :max="99" class="menu-badge">
            客服工作台
          </el-badge>
        </el-menu-item>
        <el-menu-item v-if="userStore.role === 3" index="/teacher">讲师中心</el-menu-item>
        <el-menu-item v-if="userStore.role === 2" index="/apply-teacher">讲师入驻</el-menu-item>
        <el-menu-item v-if="userStore.role === 1 || userStore.role === 0" index="/ops/users">
          用户管理
        </el-menu-item>
        <el-menu-item v-if="userStore.role === 1 || userStore.role === 0" index="/ops/courses">
          课程管理
        </el-menu-item>
        <el-menu-item v-if="userStore.role === 1 || userStore.role === 0" index="/ops/teacher-applies">
          讲师审核
        </el-menu-item>
        <el-menu-item v-if="userStore.role === 1 || userStore.role === 0" index="/ops/coupons">
          优惠券管理
        </el-menu-item>
        <el-menu-item v-if="userStore.role === 1 || userStore.role === 0" index="/ops/policies">
          规则库管理
        </el-menu-item>
        <el-menu-item-group v-if="userStore.role === 0" title="超管控制台">
          <el-menu-item index="/admin/dashboard">管理控制台</el-menu-item>
          <el-menu-item index="/admin/users">用户管理·超管</el-menu-item>
          <el-menu-item index="/admin/courses">课程管理·超管</el-menu-item>
          <el-menu-item index="/admin/orders">订单管理·超管</el-menu-item>
        </el-menu-item-group>
        <el-menu-item index="/home">返回首页</el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <span class="welcome">
          {{ userStore.nickname }}（{{ userStore.roleName }}）
        </span>
        <div class="header-actions">
          <el-badge :value="unread" :hidden="unread === 0">
            <el-button link @click="router.push('/messages')">消息中心</el-button>
          </el-badge>
          <el-button link type="danger" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}

.aside {
  border-right: 1px solid #e5e7eb;
  background: #fff;
}

.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-weight: 600;
  font-size: 16px;
  border-bottom: 1px solid #f0f0f0;
  cursor: pointer;
}

.aside :deep(.el-menu) {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
}

.welcome {
  color: #606266;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 16px;
}

.main {
  background: #f5f7fa;
}
.menu-badge {
  width: 100%;
}
.menu-badge :deep(.el-badge__content) {
  margin-top: 4px;
}
</style>
