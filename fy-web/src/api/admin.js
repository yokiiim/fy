import request from '../utils/request'

// 超管端用户列表（可按 role 筛选）
export function getAdminUsers(params) {
  return request({
    url: '/admin/users',
    method: 'get',
    params,
  })
}

// 禁用/启用用户
export function updateAdminUserStatus(id, status) {
  return request({
    url: `/admin/users/${id}/status`,
    method: 'post',
    params: { status },
  })
}

// 直接设置用户角色（任命运营/讲师等）
export function updateUserRole(id, role) {
  return request({
    url: `/admin/users/${id}/role`,
    method: 'post',
    params: { role },
  })
}

// 重置用户密码为默认密码 123456（返回新密码）
export function resetUserPassword(id) {
  return request({
    url: `/admin/users/${id}/reset-password`,
    method: 'post',
  })
}

// 超管端课程列表（可看所有状态）
export function getAdminCourses(params) {
  return request({
    url: '/admin/courses',
    method: 'get',
    params,
  })
}

// 课程上下架
export function updateAdminCourseStatus(id, status) {
  return request({
    url: `/admin/courses/${id}/status`,
    method: 'post',
    params: { status },
  })
}

// 超管工作台统计（用户数、课程数、订单数与营收）
export function getAdminStats() {
  return request({
    url: '/admin/stats',
    method: 'get',
  })
}

// 超管端全平台订单列表（可按状态/关键词/时间范围筛选）
export function getAdminOrders(params) {
  return request({
    url: '/admin/orders',
    method: 'get',
    params,
  })
}

// 关闭待支付订单
export function closeAdminOrder(id) {
  return request({
    url: `/admin/orders/${id}/close`,
    method: 'post',
  })
}

// 退款（仅已支付订单）
export function refundAdminOrder(id) {
  return request({
    url: `/admin/orders/${id}/refund`,
    method: 'post',
  })
}
