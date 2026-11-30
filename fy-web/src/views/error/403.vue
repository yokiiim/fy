<script setup>
import { useRouter } from 'vue-router'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()

function goBack() {
  // 有历史记录时回退，否则回首页
  if (window.history.length > 1) {
    router.back()
  } else {
    router.replace('/')
  }
}
</script>

<template>
  <div class="forbidden">
    <h1>403</h1>
    <p>无权访问该页面</p>
    <span class="tip">当前身份：{{ userStore.roleName }}</span>
    <el-button type="primary" @click="goBack">返回上一页</el-button>
  </div>
</template>

<style scoped>
.forbidden {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.forbidden h1 {
  margin: 0;
  font-size: 72px;
  color: #c0c4cc;
}

.tip {
  font-size: 13px;
  color: #909399;
}
</style>
