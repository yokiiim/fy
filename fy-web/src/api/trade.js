import request from '../utils/request'

// 下单（可传优惠券 ID）
export function createOrder(params) {
  return request({
    url: '/trade/order',
    method: 'post',
    params,
  })
}

// 模拟支付
export function payOrder(orderId, channel = 'mock') {
  return request({
    url: `/trade/pay/${orderId}`,
    method: 'post',
    params: { channel },
  })
}

// 我的订单列表
export function getMyOrders() {
  return request({
    url: '/trade/orders',
    method: 'get',
  })
}
