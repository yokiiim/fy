package com.fy.ops.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.service.CourseService;
import com.fy.course.service.TeacherApplyService;
import com.fy.promotion.entity.Coupon;
import com.fy.promotion.service.CouponService;
import com.fy.ops.service.MessageReachService;
import com.fy.message.entity.MessageReachDaily;
import com.fy.user.entity.User;
import com.fy.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * 运营后台（路径 /api/ops/**）
 * 拦截器校验 JWT 中 role=1（运营）
 * 提供课程管理、用户管理能力（复用 CourseService / UserService）
 */
@RestController
@RequestMapping("/api/ops")
public class OpsController {

    @Autowired
    private CourseService courseService;

    @Autowired
    private UserService userService;

    @Autowired
    private TeacherApplyService teacherApplyService;

    @Autowired
    private CouponService couponService;

    @Autowired
    private MessageReachService messageReachService;

    /**
     * 提醒触达日报：不传日期统计今天，可重复调用（结果幂等）
     * GET /api/ops/message-reach?date=2026-11-20
     */
    @GetMapping("/message-reach")
    public Result<MessageReachDaily> messageReach(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success(messageReachService.refresh(date == null ? LocalDate.now() : date));
    }

    // ===== 课程管理 =====

    /**
     * 课程列表（可按状态、关键词筛选）
     * GET /api/ops/courses?pageNum=1&pageSize=10&status=2&keyword=Redis
     */
    @GetMapping("/courses")
    public Result<Page<Course>> courses(@RequestParam(defaultValue = "1") int pageNum,
                                        @RequestParam(defaultValue = "10") int pageSize,
                                        @RequestParam(required = false) Integer status,
                                        @RequestParam(required = false) String keyword) {
        return Result.success(courseService.pageList(pageNum, pageSize, status, keyword));
    }

    /**
     * 课程上下架
     * POST /api/ops/courses/1/status?status=2
     * status: 1-待上架 2-已上架 3-下架 4-已完结
     */
    @PostMapping("/courses/{id}/status")
    public Result<Void> updateCourseStatus(@PathVariable Long id,
                                           @RequestParam Integer status) {
        if (status < 1 || status > 4) {
            throw new BizException("status 只能是 1-待上架 2-已上架 3-下架 4-已完结");
        }
        courseService.updateStatus(id, status);
        return Result.success();
    }

    // ===== 用户管理 =====

    /**
     * 用户列表（可按角色筛选，通常查学员/讲师）
     * GET /api/ops/users?pageNum=1&pageSize=10&role=2
     */
    @GetMapping("/users")
    public Result<Page<User>> users(@RequestParam(defaultValue = "1") int pageNum,
                                    @RequestParam(defaultValue = "10") int pageSize,
                                    @RequestParam(required = false) Integer role) {
        return Result.success(userService.pageUsers(pageNum, pageSize, role));
    }

    /**
     * 禁用/启用用户
     * POST /api/ops/users/1/status?status=0
     * status: 0-禁用 1-启用
     */
    @PostMapping("/users/{id}/status")
    public Result<Void> updateUserStatus(@PathVariable Long id,
                                         @RequestParam Integer status) {
        if (status != 0 && status != 1) {
            throw new BizException("status 只能是 0（禁用）或 1（启用）");
        }
        userService.updateStatus(id, status);
        return Result.success();
    }

    // ===== 讲师入驻审批 =====

    /**
     * 讲师申请列表（可按审核状态筛选）
     * GET /api/ops/teacher-applies?pageNum=1&pageSize=10&auditStatus=0
     */
    @GetMapping("/teacher-applies")
    public Result<Page<CourseTeacher>> teacherApplies(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) Integer auditStatus) {
        return Result.success(teacherApplyService.pageApplies(pageNum, pageSize, auditStatus));
    }

    /**
     * 通过讲师申请（通过后该用户角色转为讲师）
     * POST /api/ops/teacher-applies/1/approve
     */
    @PostMapping("/teacher-applies/{id}/approve")
    public Result<Void> approve(@PathVariable Long id) {
        teacherApplyService.approve(id);
        return Result.success();
    }

    /**
     * 拒绝讲师申请
     * POST /api/ops/teacher-applies/1/reject?reason=资质不足
     */
    @PostMapping("/teacher-applies/{id}/reject")
    public Result<Void> reject(@PathVariable Long id,
                               @RequestParam String reason) {
        teacherApplyService.reject(id, reason);
        return Result.success();
    }

    // ===== 优惠券管理 =====

    /**
     * 运营创建优惠券
     * POST /api/ops/coupons
     * body: {"name":"满100减20","type":1,"threshold":10000,"amount":2000,"totalCount":100,"validStart":"2026-11-01T00:00:00","validEnd":"2026-12-31T23:59:59"}
     */
    @PostMapping("/coupons")
    public Result<Void> createCoupon(@RequestBody Coupon coupon) {
        couponService.create(coupon);
        return Result.success();
    }

    /**
     * 优惠券列表（可按状态筛选）
     * GET /api/ops/coupons?pageNum=1&pageSize=10&status=1
     */
    @GetMapping("/coupons")
    public Result<Page<Coupon>> coupons(@RequestParam(defaultValue = "1") int pageNum,
                                        @RequestParam(defaultValue = "10") int pageSize,
                                        @RequestParam(required = false) Integer status) {
        return Result.success(couponService.pageList(pageNum, pageSize, status));
    }

    /**
     * 启用/停用优惠券（status: 0-停用 1-启用）
     * POST /api/ops/coupons/1/status?status=0
     */
    @PostMapping("/coupons/{id}/status")
    public Result<Void> updateCouponStatus(@PathVariable Long id,
                                           @RequestParam Integer status) {
        couponService.setStatus(id, status);
        return Result.success();
    }
}
