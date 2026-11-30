<script setup>
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'
import { getCategoryTree } from '../api/course'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const categories = ref([])
const cateOpen = ref(false)
let closeTimer = null

// 鼠标移入/移出：延时关闭，避免移到面板途中闪退
function openCate() {
  clearTimeout(closeTimer)
  cateOpen.value = true
}

function closeCate() {
  closeTimer = setTimeout(() => {
    cateOpen.value = false
  }, 120)
}

async function loadCategories() {
  try {
    categories.value = (await getCategoryTree()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// 点击分类：带分类参数跳到课程列表
function goCategory(params) {
  cateOpen.value = false
  router.push({ path: '/course', query: params })
}

function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function handleLogout() {
  userStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/home')
}

function handleCommand(cmd) {
  if (cmd === 'logout') handleLogout()
  else router.push(cmd)
}

onMounted(loadCategories)
</script>

<template>
  <div class="public-layout">
    <header class="header">
      <div class="header-inner">
        <div class="brand" @click="router.push('/home')">副业培训平台</div>

        <nav class="nav">
          <router-link to="/home" class="nav-link" active-class="active">首页</router-link>

          <div class="nav-item" @mouseenter="openCate" @mouseleave="closeCate">
            <router-link to="/course" class="nav-link" active-class="active">课程</router-link>
            <transition name="cate-fade">
              <div v-show="cateOpen" class="cate-panel">
                <div class="cate-menu">
                  <div v-for="c1 in categories" :key="c1.id" class="cate-row">
                    <div
                      class="cate-l1"
                      @click="goCategory({ firstCateId: c1.id, categoryName: c1.name })"
                    >
                      {{ c1.name }}
                    </div>
                    <div class="cate-row-body">
                      <div v-for="c2 in c1.children" :key="c2.id" class="cate-item">
                        <span
                          class="cate-l2"
                          @click="goCategory({ firstCateId: c1.id, secondCateId: c2.id, categoryName: c2.name })"
                        >
                          {{ c2.name }}
                        </span>
                        <span
                          v-for="c3 in c2.children"
                          :key="c3.id"
                          class="cate-chip"
                          @click="goCategory({
                            firstCateId: c1.id,
                            secondCateId: c2.id,
                            thirdCateId: c3.id,
                            categoryName: c3.name,
                          })"
                        >
                          {{ c3.name }}
                        </span>
                      </div>
                    </div>
                  </div>
                </div>

                <div class="cate-footer">
                  <el-button link type="primary" @click="router.push('/course')">
                    查看全部课程 →
                  </el-button>
                </div>
              </div>
            </transition>
          </div>

          <router-link to="/chat" class="nav-link" active-class="active">AI 助手</router-link>
        </nav>

        <div class="right">
          <template v-if="userStore.isLogin">
            <el-dropdown @command="handleCommand">
              <span class="user">
                {{ userStore.nickname }}
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="/chat">AI 助手</el-dropdown-item>
                  <el-dropdown-item command="/learning">我的课表</el-dropdown-item>
                  <el-dropdown-item command="/trade/orders">我的订单</el-dropdown-item>
                  <el-dropdown-item command="/certificates">我的证书</el-dropdown-item>
                  <el-dropdown-item command="/messages">消息中心</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button type="primary" @click="goLogin">登录</el-button>
          </template>
        </div>
      </div>
    </header>

    <main class="main">
      <div class="main-inner">
        <router-view />
      </div>
    </main>
  </div>
</template>

<style scoped>
.public-layout {
  min-height: 100vh;
  background: #f5f7fa;
}

.header {
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
  position: sticky;
  top: 0;
  z-index: 10;
}

.header-inner {
  max-width: 1200px;
  margin: 0 auto;
  height: 60px;
  padding: 0 24px;
  display: flex;
  align-items: center;
  gap: 40px;
}

.brand {
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  cursor: pointer;
  white-space: nowrap;
}

.nav {
  display: flex;
  gap: 24px;
  flex: 1;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  height: 60px;
}

/* 悬停展开的下拉面板 */
.cate-panel {
  position: absolute;
  top: 100%;
  left: -40px;
  width: 760px;
  background: #fff;
  border-radius: 0 0 8px 8px;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.12);
  z-index: 20;
}

.cate-fade-enter-active,
.cate-fade-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.cate-fade-enter-from,
.cate-fade-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

.nav-link {
  color: #606266;
  text-decoration: none;
  font-size: 15px;
  line-height: 60px;
}

.nav-link.active {
  color: #409eff;
  font-weight: 500;
}

.right {
  display: flex;
  align-items: center;
}

.user {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: #303133;
  outline: none;
}

.main {
  padding: 24px 0;
}

.main-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 24px;
}

/* 课程悬停多级菜单：一级分类占一行，二三级横向排布 */
.cate-menu {
  padding: 8px 0;
}

.cate-row {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 10px 24px;
}

.cate-row:hover {
  background: #fafbfc;
}

.cate-l1 {
  width: 72px;
  flex-shrink: 0;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  cursor: pointer;
}

.cate-l1:hover {
  color: #409eff;
}

.cate-row-body {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 28px;
}

.cate-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cate-l2 {
  font-size: 13px;
  color: #606266;
  cursor: pointer;
}

.cate-l2:hover {
  color: #409eff;
}

.cate-chip {
  display: inline-block;
  padding: 3px 10px;
  font-size: 12px;
  color: #606266;
  background: #f5f7fa;
  border-radius: 12px;
  cursor: pointer;
}

.cate-chip:hover {
  color: #409eff;
  background: #ecf5ff;
}

.cate-footer {
  border-top: 1px solid #f0f0f0;
  padding: 8px 24px 12px;
  text-align: right;
}
</style>
