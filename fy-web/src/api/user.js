import request from '../utils/request'

// 密码登录（手机号 + 密码）
export function login(phone, password) {
  return request({
    url: '/user/login',
    method: 'post',
    params: { phone, password },
  })
}

// 管理员登录（要求账号 role=0）
export function adminLogin(phone, password) {
  return request({
    url: '/admin/login',
    method: 'post',
    params: { phone, password },
  })
}

// 查询用户详情
export function getUserById(id) {
  return request({
    url: `/user/${id}`,
    method: 'get',
  })
}

// 提交讲师入驻申请
export function applyTeacher(body) {
  return request({
    url: '/user/apply-teacher',
    method: 'post',
    data: body,
  })
}

// 查询自己的讲师申请状态
export function getApplyStatus() {
  return request({
    url: '/user/apply-teacher/status',
    method: 'get',
  })
}
