package com.fy.promotion.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.promotion.entity.Coupon;
import com.fy.promotion.entity.UserCoupon;
import com.fy.promotion.mapper.CouponMapper;
import com.fy.promotion.mapper.UserCouponMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 优惠券服务：创建、领取、列表、下单抵扣
 */
@Service
public class CouponService {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private UserCouponMapper userCouponMapper;

    /**
     * 运营创建优惠券
     */
    public void create(Coupon coupon) {
        coupon.setId(null);
        coupon.setReceiveCount(0);
        coupon.setStatus(1);
        couponMapper.insert(coupon);
    }

    /**
     * 运营端优惠券列表（可按状态筛选）
     */
    public Page<Coupon> pageList(int pageNum, int pageSize, Integer status) {
        Page<Coupon> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<Coupon> wrapper = new LambdaQueryWrapper<Coupon>()
                .orderByDesc(Coupon::getId);
        if (status != null) {
            wrapper.eq(Coupon::getStatus, status);
        }
        return couponMapper.selectPage(page, wrapper);
    }

    /**
     * 启用/停用优惠券
     */
    public void setStatus(Long id, Integer status) {
        Coupon coupon = couponMapper.selectById(id);
        if (coupon == null) {
            throw new BizException("优惠券不存在");
        }
        coupon.setStatus(status);
        couponMapper.updateById(coupon);
    }

    /**
     * 可领取的优惠券列表（启用 + 在有效期内）
     */
    public List<Coupon> listAvailable() {
        LocalDateTime now = LocalDateTime.now();
        return couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getStatus, 1)
                .le(Coupon::getValidStart, now)
                .ge(Coupon::getValidEnd, now));
    }

    /**
     * 用户领取（校验库存、防重复）
     */
    @Transactional
    public void receive(Long userId, Long couponId) {
        Coupon coupon = couponMapper.selectById(couponId);
        if (coupon == null || coupon.getStatus() == null || coupon.getStatus() != 1) {
            throw new BizException("优惠券不存在或已停用");
        }
        int total = coupon.getTotalCount() == null ? 0 : coupon.getTotalCount();
        int received = coupon.getReceiveCount() == null ? 0 : coupon.getReceiveCount();
        if (received >= total) {
            throw new BizException("优惠券已领完");
        }
        Long exists = userCouponMapper.selectCount(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUserId, userId)
                .eq(UserCoupon::getCouponId, couponId));
        if (exists != null && exists > 0) {
            throw new BizException("已领取过该券");
        }

        UserCoupon uc = new UserCoupon();
        uc.setCouponId(couponId);
        uc.setUserId(userId);
        uc.setStatus(0);
        userCouponMapper.insert(uc);

        coupon.setReceiveCount(received + 1);
        couponMapper.updateById(coupon);
    }

    /**
     * 我的优惠券（含券信息）
     */
    public List<Map<String, Object>> myCoupons(Long userId) {
        List<UserCoupon> ucs = userCouponMapper.selectList(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUserId, userId)
                .orderByDesc(UserCoupon::getId));
        if (ucs.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> couponIds = ucs.stream().map(UserCoupon::getCouponId).collect(Collectors.toSet());
        Map<Long, Coupon> couponMap = couponMapper.selectBatchIds(couponIds).stream()
                .collect(Collectors.toMap(Coupon::getId, c -> c));

        List<Map<String, Object>> result = new ArrayList<>();
        for (UserCoupon uc : ucs) {
            Coupon c = couponMap.get(uc.getCouponId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userCouponId", uc.getId());
            row.put("couponId", uc.getCouponId());
            row.put("status", uc.getStatus());
            row.put("useTime", uc.getUseTime());
            row.put("name", c == null ? null : c.getName());
            row.put("type", c == null ? null : c.getType());
            row.put("threshold", c == null ? null : c.getThreshold());
            row.put("amount", c == null ? null : c.getAmount());
            row.put("validEnd", c == null ? null : c.getValidEnd());
            result.add(row);
        }
        return result;
    }

    /**
     * 下单时使用优惠券：校验可用性、计算抵扣金额、标记已使用
     * 返回抵扣金额（分）
     */
    @Transactional
    public int useCoupon(Long userId, Long userCouponId, int price) {
        UserCoupon uc = userCouponMapper.selectById(userCouponId);
        if (uc == null || !uc.getUserId().equals(userId)) {
            throw new BizException("优惠券不存在");
        }
        if (uc.getStatus() == null || uc.getStatus() != 0) {
            throw new BizException("优惠券不可用");
        }
        Coupon coupon = couponMapper.selectById(uc.getCouponId());
        if (coupon == null) {
            throw new BizException("优惠券模板不存在");
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(coupon.getValidStart()) || now.isAfter(coupon.getValidEnd())) {
            uc.setStatus(2);
            userCouponMapper.updateById(uc);
            throw new BizException("优惠券已过期");
        }
        if (price < (coupon.getThreshold() == null ? 0 : coupon.getThreshold())) {
            throw new BizException("未达到使用门槛");
        }

        int discount;
        if (coupon.getType() != null && coupon.getType() == 2) {
            // 折扣：amount=85 表示 8.5 折
            discount = price - price * coupon.getAmount() / 100;
        } else {
            // 满减
            discount = coupon.getAmount();
        }
        discount = Math.min(discount, price);

        uc.setStatus(1);
        uc.setUseTime(now);
        userCouponMapper.updateById(uc);
        return discount;
    }

    /**
     * 归还优惠券（订单超时关闭时调用）
     */
    public void releaseCoupon(Long userCouponId) {
        UserCoupon uc = userCouponMapper.selectById(userCouponId);
        if (uc != null && uc.getStatus() != null && uc.getStatus() == 1) {
            uc.setStatus(0);
            uc.setUseTime(null);
            userCouponMapper.updateById(uc);
        }
    }
}
