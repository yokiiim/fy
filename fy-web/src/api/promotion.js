import request from '../utils/request'

// 可领取的优惠券
export function getAvailableCoupons() {
  return request({
    url: '/promotion/coupons',
    method: 'get',
  })
}

// 领取优惠券
export function receiveCoupon(couponId) {
  return request({
    url: `/promotion/coupons/${couponId}/receive`,
    method: 'post',
  })
}

// 我的优惠券
export function getMyCoupons() {
  return request({
    url: '/promotion/coupons/my',
    method: 'get',
  })
}
