import request from '../utils/request'

// 当前用户的消息分页列表
export function getMessages(params) {
  return request({
    url: '/message/list',
    method: 'get',
    params,
  })
}

// 未读消息数
export function getUnreadCount() {
  return request({
    url: '/message/unread-count',
    method: 'get',
  })
}

// 标记已读（只能标记自己的消息）
export function readMessage(id) {
  return request({
    url: `/message/read/${id}`,
    method: 'post',
  })
}

// 全部已读
export function readAllMessages() {
  return request({
    url: '/message/read-all',
    method: 'post',
  })
}
