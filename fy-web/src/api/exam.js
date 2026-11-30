import request from '../utils/request'

// 随机抽题
export function getExamQuestions(courseId, count = 10) {
  return request({
    url: '/exam/questions',
    method: 'get',
    params: { courseId, count },
  })
}

// 提交考试（answers: { 题目ID: 答案 }）
export function submitExam(courseId, answers) {
  return request({
    url: '/exam/submit',
    method: 'post',
    params: { courseId },
    data: answers,
  })
}

// 最近一次考试记录
export function getLatestExamRecord(courseId) {
  return request({
    url: '/exam/records/latest',
    method: 'get',
    params: { courseId },
  })
}

// 我的考试历史
export function getExamRecords() {
  return request({
    url: '/exam/records',
    method: 'get',
  })
}
