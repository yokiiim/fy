import request from '../utils/request'

// 课程作业列表
export function getHomeworkList(courseId) {
  return request({
    url: '/learning/homework',
    method: 'get',
    params: { courseId },
  })
}

// 我的作业提交记录（含批改结果）
export function getMySubmissions(courseId) {
  return request({
    url: '/learning/homework/my',
    method: 'get',
    params: { courseId },
  })
}

// 提交作业
export function submitHomework(homeworkId, content) {
  return request({
    url: `/learning/homework/${homeworkId}/submit`,
    method: 'post',
    data: { content },
  })
}
