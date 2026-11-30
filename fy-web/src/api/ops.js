import request from '../utils/request'

// 讲师申请审核列表
export function getTeacherApplies(params) {
  return request({
    url: '/ops/teacher-applies',
    method: 'get',
    params,
  })
}

// 通过讲师申请
export function approveApply(id) {
  return request({
    url: `/ops/teacher-applies/${id}/approve`,
    method: 'post',
  })
}

// 拒绝讲师申请
export function rejectApply(id, reason) {
  return request({
    url: `/ops/teacher-applies/${id}/reject`,
    method: 'post',
    params: { reason },
  })
}

// 运营端课程列表
export function getOpsCourses(params) {
  return request({
    url: '/ops/courses',
    method: 'get',
    params,
  })
}

// 课程上下架
export function updateOpsCourseStatus(id, status) {
  return request({
    url: `/ops/courses/${id}/status`,
    method: 'post',
    params: { status },
  })
}

// 运营端用户列表
export function getOpsUsers(params) {
  return request({
    url: '/ops/users',
    method: 'get',
    params,
  })
}

// 禁用/启用用户
export function updateOpsUserStatus(id, status) {
  return request({
    url: `/ops/users/${id}/status`,
    method: 'post',
    params: { status },
  })
}

// 优惠券列表
export function getOpsCoupons(params) {
  return request({
    url: '/ops/coupons',
    method: 'get',
    params,
  })
}

// 创建优惠券
export function createCoupon(data) {
  return request({
    url: '/ops/coupons',
    method: 'post',
    data,
  })
}

// 启用/停用优惠券
export function updateOpsCouponStatus(id, status) {
  return request({
    url: `/ops/coupons/${id}/status`,
    method: 'post',
    params: { status },
  })
}

// 规则库分页
export function getOpsPolicies(params) {
  return request({
    url: '/ops/policies',
    method: 'get',
    params,
  })
}

// 新增规则
export function createOpsPolicy(data) {
  return request({
    url: '/ops/policies',
    method: 'post',
    data,
  })
}

// 编辑规则
export function updateOpsPolicy(id, data) {
  return request({
    url: `/ops/policies/${id}`,
    method: 'put',
    data,
  })
}

// 规则命中预览（dry-run，不写命中统计）
export function previewOpsPolicy(data) {
  return request({
    url: '/ops/policies/preview',
    method: 'post',
    data,
  })
}

// 启用/停用规则
export function updateOpsPolicyStatus(id, status) {
  return request({
    url: `/ops/policies/${id}/status`,
    method: 'post',
    params: { status },
  })
}
