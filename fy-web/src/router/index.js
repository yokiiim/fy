import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/login/index.vue'),
    meta: { title: '登录', public: true },
  },
  // 公共区域：游客可访问，顶部导航布局
  {
    path: '/',
    component: () => import('../layout/PublicLayout.vue'),
    children: [
      { path: '', redirect: '/home' },
      {
        path: 'home',
        name: 'home',
        component: () => import('../views/home/index.vue'),
        meta: { title: '首页', public: true },
      },
      {
        path: 'course',
        name: 'course',
        component: () => import('../views/course/index.vue'),
        meta: { title: '课程列表', public: true },
      },
      {
        path: 'course/:id',
        name: 'course-detail',
        component: () => import('../views/course/detail.vue'),
        meta: { title: '课程详情', public: true },
      },
      {
        path: 'chat',
        name: 'chat',
        component: () => import('../views/chat/index.vue'),
        meta: { title: 'AI 助手', public: true },
      },
    ],
  },
  // 个人中心：需要登录，侧边栏布局
  {
    path: '/',
    component: () => import('../layout/index.vue'),
    children: [
      {
        path: 'learning',
        name: 'learning',
        component: () => import('../views/learning/index.vue'),
        meta: { title: '我的课表' },
      },
      {
        path: 'trade/order/:courseId',
        name: 'trade-order',
        component: () => import('../views/trade/order.vue'),
        meta: { title: '确认订单' },
      },
      {
        path: 'trade/orders',
        name: 'trade-orders',
        component: () => import('../views/trade/list.vue'),
        meta: { title: '我的订单' },
      },
      {
        path: 'exam/:courseId',
        name: 'exam',
        component: () => import('../views/exam/index.vue'),
        meta: { title: '结业考试' },
      },
      {
        path: 'certificates',
        name: 'certificates',
        component: () => import('../views/certificate/index.vue'),
        meta: { title: '我的证书' },
      },
      {
        path: 'support',
        name: 'support',
        component: () => import('../views/support/index.vue'),
        meta: { title: '我的工单' },
      },
      {
        path: 'service/workbench',
        name: 'service-workbench',
        component: () => import('../views/service/workbench.vue'),
        meta: { title: '客服工作台', roles: [5, 0] },
      },
      {
        path: 'homework/:courseId',
        name: 'homework',
        component: () => import('../views/homework/index.vue'),
        meta: { title: '课程作业' },
      },
      {
        path: 'messages',
        name: 'messages',
        component: () => import('../views/message/index.vue'),
        meta: { title: '消息中心' },
      },
      {
        path: 'cart',
        name: 'cart',
        component: () => import('../views/cart/index.vue'),
        meta: { title: '购物车' },
      },
      {
        path: 'favorites',
        name: 'favorites',
        component: () => import('../views/favorite/index.vue'),
        meta: { title: '我的收藏' },
      },
      {
        path: 'coupons',
        name: 'coupons',
        component: () => import('../views/coupon/index.vue'),
        meta: { title: '优惠中心' },
      },
      {
        path: 'teacher',
        name: 'teacher',
        component: () => import('../views/teacher/index.vue'),
        meta: { title: '讲师中心', roles: [3, 0] },
      },
      {
        path: 'teacher/course/:courseId',
        name: 'teacher-course',
        component: () => import('../views/teacher/course.vue'),
        meta: { title: '课程工作台', roles: [3, 0] },
      },
      {
        path: 'teacher/students',
        name: 'teacher-students',
        component: () => import('../views/teacher/students.vue'),
        meta: { title: '我的学员', roles: [3, 0] },
      },
      {
        path: 'apply-teacher',
        name: 'apply-teacher',
        component: () => import('../views/apply-teacher/index.vue'),
        meta: { title: '讲师入驻申请' },
      },
      {
        path: 'ops/users',
        name: 'ops-users',
        component: () => import('../views/ops/user.vue'),
        meta: { title: '用户管理', roles: [1, 0] },
      },
      {
        path: 'ops/teacher-applies',
        name: 'ops-teacher-applies',
        component: () => import('../views/ops/teacher-apply.vue'),
        meta: { title: '讲师入驻审核', roles: [1, 0] },
      },
      {
        path: 'ops/courses',
        name: 'ops-courses',
        component: () => import('../views/ops/course.vue'),
        meta: { title: '课程管理', roles: [1, 0] },
      },
      {
        path: 'ops/coupons',
        name: 'ops-coupons',
        component: () => import('../views/ops/coupon.vue'),
        meta: { title: '优惠券管理', roles: [1, 0] },
      },
      {
        path: 'ops/policies',
        name: 'ops-policies',
        component: () => import('../views/ops/policy.vue'),
        meta: { title: '规则库管理', roles: [1, 0] },
      },
      // 超级管理员专属区域
      {
        path: 'admin/dashboard',
        name: 'admin-dashboard',
        component: () => import('../views/admin/dashboard.vue'),
        meta: { title: '管理控制台', roles: [0] },
      },
      {
        path: 'admin/users',
        name: 'admin-users',
        component: () => import('../views/admin/user.vue'),
        meta: { title: '用户管理（超管）', roles: [0] },
      },
      {
        path: 'admin/courses',
        name: 'admin-courses',
        component: () => import('../views/admin/course.vue'),
        meta: { title: '课程管理（超管）', roles: [0] },
      },
      {
        path: 'admin/orders',
        name: 'admin-orders',
        component: () => import('../views/admin/order.vue'),
        meta: { title: '订单管理（超管）', roles: [0] },
      },
    ],
  },
  {
    path: '/403',
    name: 'forbidden',
    component: () => import('../views/error/403.vue'),
    meta: { title: '无权访问', public: true },
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('../views/error/404.vue'),
    meta: { title: '页面不存在', public: true },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 路由守卫：公共页面游客可访问，其余页面需登录；已登录不再进入登录页
// meta.roles 存在时校验当前角色，越权直接跳 403
router.beforeEach(to => {
  const raw = localStorage.getItem('fy_user')
  const isPublic = to.matched.some(record => record.meta.public)

  if (!isPublic && !raw) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (to.path === '/login' && raw) {
    return { path: '/' }
  }

  if (to.meta.roles && raw) {
    let role = null
    try {
      role = JSON.parse(raw)?.role
    } catch (e) {
      role = null
    }
    if (!to.meta.roles.includes(role)) {
      return { path: '/403' }
    }
  }

  return true
})

export default router
