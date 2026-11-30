import { defineStore } from 'pinia'
import { login as loginApi } from '../api/user'

// localStorage 中保存登录用户与 JWT 的 key
const USER_KEY = 'fy_user'
const TOKEN_KEY = 'fy_token'

// 从 localStorage 读取已登录用户，刷新页面后保持登录态
function loadUser() {
  const raw = localStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch (e) {
    return null
  }
}

function loadToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export const useUserStore = defineStore('user', {
  state: () => ({
    user: loadUser(),
    token: loadToken(),
  }),
  getters: {
    // 登录态以 token 为准
    isLogin: state => !!state.token,
    userId: state => state.user?.id ?? null,
    role: state => state.user?.role ?? null,
    nickname: state => state.user?.nickname || state.user?.phone || '用户',
    // 角色名称映射：0-超管 1-运营 2-学员 3-讲师 4-客户 5-客服
    roleName: state => {
      const map = { 0: '超级管理员', 1: '运营', 2: '学员', 3: '讲师', 4: '客户', 5: '客服' }
      return map[state.user?.role] ?? '未知'
    },
    isAdmin: state => state.user?.role === 0,
  },
  actions: {
    // 登录并保存 token 与用户信息
    async login(phone, password) {
      const { token, user } = await loginApi(phone, password)
      this.token = token
      this.user = user
      localStorage.setItem(TOKEN_KEY, token)
      localStorage.setItem(USER_KEY, JSON.stringify(user))
      return user
    },
    // 退出登录
    logout() {
      this.user = null
      this.token = ''
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    },
  },
})
