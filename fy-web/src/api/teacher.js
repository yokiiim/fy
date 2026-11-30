import request from '../utils/request'

// 我的课程（讲师）
export function getTeacherCourses() {
  return request({
    url: '/teacher/courses',
    method: 'get',
  })
}

// 我的学员（讲师）
export function getTeacherStudents() {
  return request({
    url: '/teacher/students',
    method: 'get',
  })
}

// 学员学习进度（按课程）
export function getStudentProgress(courseId) {
  return request({
    url: '/teacher/students/progress',
    method: 'get',
    params: { courseId },
  })
}

// 考试成绩分析（按课程）
export function getExamAnalysis(courseId) {
  return request({
    url: '/teacher/exam/analysis',
    method: 'get',
    params: { courseId },
  })
}

// 布置作业
export function createHomework(body) {
  return request({
    url: '/teacher/homework',
    method: 'post',
    data: body,
  })
}

// 某作业的提交列表
export function getHomeworkSubmissions(homeworkId) {
  return request({
    url: `/teacher/homework/${homeworkId}/submissions`,
    method: 'get',
  })
}

// 批改作业
export function reviewSubmission(submissionId, params) {
  return request({
    url: `/teacher/homework/submissions/${submissionId}/review`,
    method: 'post',
    params,
  })
}

// 创建线下场次
export function createSession(body) {
  return request({
    url: '/teacher/sessions',
    method: 'post',
    data: body,
  })
}

// 场次报名名单
export function getSessionEnrolls(sessionId) {
  return request({
    url: `/teacher/sessions/${sessionId}/enrolls`,
    method: 'get',
  })
}
