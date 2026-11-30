package com.fy.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.common.util.JwtUtil;
import com.fy.course.entity.Course;
import com.fy.course.mapper.CourseMapper;
import com.fy.course.service.CourseService;
import com.fy.user.entity.User;
import com.fy.user.service.UserService;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.service.TradeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理员接口（所有路径 /api/admin/**）
 * AdminInterceptor 会拦截除 /api/admin/login 外的所有请求，
 * 要求 JWT 中的 role=0（超级管理员）
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @Autowired
    private UserService userService;

    @Autowired
    private CourseService courseService;

    @Autowired
    private TradeService tradeService;

    @Autowired
    private JwtUtil jwtUtil;

    /**
     * 管理员登录（放行，不拦截），返回 {token, user}
     * 要求账号 role=0（超级管理员），否则拒绝
     * POST /api/admin/login
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestParam String phone,
                                             @RequestParam String password) {
        User user = userService.login(phone, password);
        if (user.getRole() == null || user.getRole() != 0) {
            throw new BizException("该账号不是管理员，无法登录管理端");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createToken(user.getId(), user.getRole()));
        data.put("user", user);
        return Result.success(data);
    }

    // ===== 用户管理 =====

    /**
     * 用户列表（可按 role 筛选）
     * GET /api/admin/users?pageNum=1&pageSize=10&role=2
     */
    @GetMapping("/users")
    public Result<Page<User>> users(@RequestParam(defaultValue = "1") int pageNum,
                                    @RequestParam(defaultValue = "10") int pageSize,
                                    @RequestParam(required = false) Integer role) {
        return Result.success(userService.pageUsers(pageNum, pageSize, role));
    }

    /**
     * 禁用/启用用户
     * POST /api/admin/users/1/status?status=0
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

    // ===== 课程管理 =====

    /**
     * 课程列表（管理端看所有状态）
     * GET /api/admin/courses?pageNum=1&pageSize=10&status=
     */
    @GetMapping("/courses")
    public Result<Page<Course>> courses(@RequestParam(defaultValue = "1") int pageNum,
                                        @RequestParam(defaultValue = "10") int pageSize,
                                        @RequestParam(required = false) Integer status) {
        return Result.success(courseService.pageList(pageNum, pageSize, status));
    }

    /**
     * 课程上架/下架
     * POST /api/admin/courses/1/status?status=2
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

    /**
     * 直接设置用户角色（超管任命运营等）
     * POST /api/admin/users/1/role?role=1
     * role: 0-超管 1-运营 2-学员 3-讲师 4-客户
     */
    @PostMapping("/users/{id}/role")
    public Result<Void> updateRole(@PathVariable Long id,
                                   @RequestParam Integer role) {
        if (role < 0 || role > 4) {
            throw new BizException("role 只能是 0-超管 1-运营 2-学员 3-讲师 4-客户");
        }
        userService.setRole(id, role);
        return Result.success();
    }

    /**
     * 重置用户密码为默认密码 123456（返回新密码，方便管理员告知用户）
     * POST /api/admin/users/1/reset-password
     */
    @PostMapping("/users/{id}/reset-password")
    public Result<String> resetPassword(@PathVariable Long id) {
        return Result.success(userService.resetPassword(id));
    }

    // ===== 平台概览统计 =====

    /**
     * 超管工作台统计（用户数、课程数、订单数与营收）
     * GET /api/admin/stats
     */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userService.countAll());
        data.put("courseCount", courseService.countAll());
        data.putAll(tradeService.orderStats());
        return Result.success(data);
    }

    // ===== 订单管理 =====

    /**
     * 全平台订单列表（支持状态、关键词、时间范围筛选）
     * GET /api/admin/orders?pageNum=1&pageSize=10&status=2&keyword=139&startTime=2026-11-01 00:00:00&endTime=2026-11-30 23:59:59
     * status: 1-待支付 2-已支付 3-已关闭 4-已完成 5-已退款 6-退款中
     */
    @GetMapping("/orders")
    public Result<Page<TradeOrder>> orders(@RequestParam(defaultValue = "1") int pageNum,
                                           @RequestParam(defaultValue = "10") int pageSize,
                                           @RequestParam(required = false) Integer status,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String startTime,
                                           @RequestParam(required = false) String endTime) {
        return Result.success(tradeService.pageAllOrders(pageNum, pageSize, status,
                keyword, parseTime(startTime), parseTime(endTime)));
    }

    /**
     * 关闭待支付订单（归还优惠券）
     * POST /api/admin/orders/{id}/close
     */
    @PostMapping("/orders/{id}/close")
    public Result<Void> closeOrder(@PathVariable Long id) {
        tradeService.adminCloseOrder(id);
        return Result.success();
    }

    /**
     * 退款（仅已支付订单；回收课表与学习人数，归还优惠券）
     * POST /api/admin/orders/{id}/refund
     */
    @PostMapping("/orders/{id}/refund")
    public Result<Void> refundOrder(@PathVariable Long id) {
        tradeService.adminRefundOrder(id);
        return Result.success();
    }

    /**
     * 解析前端传来的 yyyy-MM-dd HH:mm:ss 时间，空值返回 null
     */
    private LocalDateTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim().replace(' ', 'T'));
        } catch (Exception e) {
            throw new BizException("时间格式错误，应为 yyyy-MM-dd HH:mm:ss");
        }
    }
}
