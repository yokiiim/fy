import request from '../utils/request'

// ---------------- 用户侧：我的工单 ----------------

export function createTicket(data) {
  return request({ url: '/tickets', method: 'post', data })
}

export function getMyTickets() {
  return request({ url: '/tickets/my', method: 'get' })
}

export function getTicketDetail(id) {
  return request({ url: `/tickets/${id}`, method: 'get' })
}

export function replyTicket(id, content) {
  return request({ url: `/tickets/${id}/messages`, method: 'post', data: { content } })
}

// 满意度评价（1-5 星，工单解决/关闭后本人可评一次）
export function rateTicket(id, score) {
  return request({ url: `/tickets/${id}/rate`, method: 'post', data: { score } })
}

// ---------------- 客服侧：工作台 ----------------

export function getAgentTickets(params) {
  return request({ url: '/service/tickets', method: 'get', params })
}

export function getAgentTicketDetail(id) {
  return request({ url: `/service/tickets/${id}`, method: 'get' })
}

export function claimTicket(id) {
  return request({ url: `/service/tickets/${id}/claim`, method: 'post' })
}

export function agentReply(id, content, quickReplyId) {
  return request({ url: `/service/tickets/${id}/reply`, method: 'post', data: { content, quickReplyId } })
}

export function transferTicket(id, targetAgentId, reason) {
  return request({ url: `/service/tickets/${id}/transfer`, method: 'post', data: { targetAgentId, reason } })
}

export function resolveTicket(id, remark) {
  return request({ url: `/service/tickets/${id}/resolve`, method: 'post', data: { remark } })
}

export function closeTicket(id) {
  return request({ url: `/service/tickets/${id}/close`, method: 'post' })
}

export function getServiceStats() {
  return request({ url: '/service/stats/today', method: 'get' })
}

// 客服角标：待认领 + 等回复
export function getServiceUnread() {
  return request({ url: '/service/unread', method: 'get' })
}

export function getPolicies(keyword) {
  return request({ url: '/service/policies', method: 'get', params: { keyword } })
}

// 转派候选人：启用状态的客服
export function getAgentOptions() {
  return request({ url: '/service/agents', method: 'get' })
}

export function getQuickReplies() {
  return request({ url: '/service/quick-replies', method: 'get' })
}

export function useQuickReply(id) {
  return request({ url: `/service/quick-replies/${id}/use`, method: 'post' })
}
