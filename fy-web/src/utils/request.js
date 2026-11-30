import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'fy_token'
const USER_KEY = 'fy_user'

const request = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

let redirecting = false

// 清除本地登录态
function clearLogin() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

// 登录态失效：清 token 并回登录页（带来源地址）
function backToLogin() {
  clearLogin()
  if (redirecting || window.location.pathname === '/login') return
  redirecting = true
  const redirect = encodeURIComponent(window.location.pathname + window.location.search)
  window.location.href = `/login?redirect=${redirect}`
}

// 请求拦截器：携带 JWT，后端据此识别身份（不再传 userId / X-User-Role）
request.interceptors.request.use(config => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  response => {
    const result = response.data

    if (result.code === 200) {
      return result.data
    }

    // 未登录 / token 过期
    if (result.code === 401) {
      ElMessage.error(result.message || '登录已过期，请重新登录')
      backToLogin()
      return Promise.reject(new Error(result.message))
    }

    const message = result.message || '请求失败'
    ElMessage.error(message)
    return Promise.reject(new Error(message))
  },
  error => {
    const status = error.response?.status
    const body = error.response?.data

    if (status === 401 || body?.code === 401) {
      ElMessage.error(body?.message || '登录已过期，请重新登录')
      backToLogin()
      return Promise.reject(error)
    }

    const message = body?.message || '网络异常或后端服务未启动'
    ElMessage.error(message)
    return Promise.reject(error)
  },
)

export default request
