<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const form = ref({ phone: '', password: '' })
const loading = ref(false)

async function handleLogin() {
  if (!form.value.phone || !form.value.password) {
    ElMessage.warning('请输入手机号和密码')
    return
  }

  loading.value = true
  try {
    const user = await userStore.login(form.value.phone, form.value.password)
    ElMessage.success(`欢迎回来，${user.nickname || user.phone}`)
    // 有来源页则回来源页；否则超管直达管理控制台，其余用户回首页
    const redirect = route.query.redirect || (user.role === 0 ? '/admin/dashboard' : '/')
    router.replace(redirect)
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <h2 class="title">副业培训平台</h2>
      <el-form label-position="top">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            show-password
            @keyup.enter="handleLogin"
          />
        </el-form-item>
        <el-button type="primary" class="submit" :loading="loading" @click="handleLogin">
          登录
        </el-button>
      </el-form>
      <p class="tip">还没有账号？先通过后端注册接口创建账号，后续可补充注册页</p>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
}

.login-card {
  width: 360px;
}

.title {
  margin: 0 0 24px;
  text-align: center;
  font-size: 22px;
}

.submit {
  width: 100%;
}

.tip {
  margin: 16px 0 0;
  font-size: 12px;
  color: #909399;
  text-align: center;
}
</style>
