import request from '../utils/request'

// 顶级评论分页
export function getReviews(courseId, params) {
  return request({
    url: `/course/${courseId}/reviews`,
    method: 'get',
    params,
  })
}

// 某条评论的回复列表
export function getReplies(reviewId) {
  return request({
    url: `/course/reviews/${reviewId}/replies`,
    method: 'get',
  })
}

// 发表评论（含评分）
export function addReview(courseId, body) {
  return request({
    url: `/course/${courseId}/reviews`,
    method: 'post',
    data: body,
  })
}

// 回复评论
export function replyReview(reviewId, body) {
  return request({
    url: `/course/reviews/${reviewId}/reply`,
    method: 'post',
    data: body,
  })
}

// 点赞/点踩：type=1 赞，0 踩
export function voteReview(reviewId, type) {
  return request({
    url: `/course/reviews/${reviewId}/vote`,
    method: 'post',
    params: { type },
  })
}

// 评分汇总（平均分 + 星级分布）
export function getRatingSummary(courseId) {
  return request({
    url: `/course/${courseId}/rating/summary`,
    method: 'get',
  })
}

// 打分/改分
export function rateCourse(courseId, body) {
  return request({
    url: `/course/${courseId}/rating`,
    method: 'post',
    data: body,
  })
}
