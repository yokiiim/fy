package com.fy.promotion.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.promotion.entity.Coupon;
import com.fy.promotion.service.CouponService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 优惠券接口（路径 /api/promotion/**）
 * 领取人 / 归属人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/promotion")
public class CouponController {

    @Autowired
    private CouponService couponService;

    /**
     * 可领取的优惠券列表
     * GET /api/promotion/coupons
     */
    @GetMapping("/coupons")
    public Result<List<Coupon>> available() {
        return Result.success(couponService.listAvailable());
    }

    /**
     * 领取优惠券
     * POST /api/promotion/coupons/1/receive
     */
    @PostMapping("/coupons/{couponId}/receive")
    public Result<Void> receive(@PathVariable Long couponId) {
        couponService.receive(UserContext.requireUserId(), couponId);
        return Result.success();
    }

    /**
     * 我的优惠券（含券信息）
     * GET /api/promotion/coupons/my
     */
    @GetMapping("/coupons/my")
    public Result<List<Map<String, Object>>> my() {
        return Result.success(couponService.myCoupons(UserContext.requireUserId()));
    }
}
