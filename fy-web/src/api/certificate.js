import request from '../utils/request'

// 领取证书（考试及格后可领，重复领取返回已有证书）
export function issueCertificate(courseId) {
  return request({
    url: '/learning/certificate',
    method: 'post',
    params: { courseId },
  })
}

// 我的证书列表
export function getMyCertificates() {
  return request({
    url: '/learning/certificates',
    method: 'get',
  })
}

// 证书详情（含课程名、证书名称/说明、学员昵称）
export function getCertificateDetail(id) {
  return request({
    url: `/learning/certificate/${id}`,
    method: 'get',
  })
}
