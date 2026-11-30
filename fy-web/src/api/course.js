import request from '../utils/request'

export function getHotCourses(topN = 10) {
  return request({
    url: '/course/hot',
    method: 'get',
    params: { topN },
  })
}

// 课程分类树（一级 -> 二级 -> 三级）
export function getCategoryTree() {
  return request({
    url: '/course/categories',
    method: 'get',
  })
}

// 分页查询课程列表（支持关键词、分类、授课方式筛选）
export function getCoursePage(params) {
  return request({
    url: '/course/page',
    method: 'get',
    params,
  })
}

// 课程详情聚合（课程 + 讲师 + 目录 + 评分 + 最新评价）
export function getCourseDetail(id) {
  return request({
    url: `/course/${id}/detail`,
    method: 'get',
  })
}

// 线下课程场次列表
export function getCourseSessions(courseId) {
  return request({
    url: `/course/${courseId}/sessions`,
    method: 'get',
  })
}

// 我报名的场次 ID 列表
export function getMyEnrolledSessions(courseId) {
  return request({
    url: '/course/sessions/enrolled',
    method: 'get',
    params: { courseId },
  })
}

// 报名线下场次
export function enrollSession(sessionId) {
  return request({
    url: `/course/sessions/${sessionId}/enroll`,
    method: 'post',
  })
}

// 收藏/取消收藏（重复调用即取消）
export function toggleFavorite(courseId) {
  return request({
    url: `/course/${courseId}/favorite`,
    method: 'post',
  })
}

// 我的收藏
export function getFavorites() {
  return request({
    url: '/course/favorites',
    method: 'get',
  })
}

// 加入购物车
export function addCart(courseId) {
  return request({
    url: `/course/${courseId}/cart`,
    method: 'post',
  })
}

// 我的购物车
export function getCart() {
  return request({
    url: '/course/cart',
    method: 'get',
  })
}

// 移除购物车
export function removeCart(courseId) {
  return request({
    url: `/course/cart/${courseId}`,
    method: 'delete',
  })
}
