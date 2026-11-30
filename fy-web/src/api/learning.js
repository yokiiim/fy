import request from '../utils/request'

// 我的已购课程（含学习进度统计）
export function getMyCourses() {
  return request({
    url: '/learning/my-courses',
    method: 'get',
  })
}

// 我的课表（某课程下的小节与学习状态）
export function getMyLessons(courseId) {
  return request({
    url: '/learning/lessons',
    method: 'get',
    params: { courseId },
  })
}

// 学习进度（含每个小节的播放位置 moment）
export function getProgress(courseId) {
  return request({
    url: '/learning/progress',
    method: 'get',
    params: { courseId },
  })
}

// 上报学习进度（播放到某秒时调用，finished 表示是否学完）
export function reportProgress(params) {
  return request({
    url: '/learning/record',
    method: 'post',
    params,
  })
}
