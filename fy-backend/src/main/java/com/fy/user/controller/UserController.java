package com.fy.user.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.common.util.JwtUtil;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.service.TeacherApplyService;
import com.fy.user.entity.User;
import com.fy.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 用户接口
 * 登录成功后返回 JWT，后续请求通过 Authorization: Bearer <token> 识别身份。
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private TeacherApplyService teacherApplyService;

    @Autowired
    private JwtUtil jwtUtil;

    /**
     * 发送验证码
     * POST /api/user/sms?phone=13800138000
     */
    @PostMapping("/sms")
    public Result<Void> sendSms(@RequestParam String phone) {
        userService.sendSmsCode(phone);
        return Result.success();
    }

    /**
     * 注册
     * POST /api/user/register
     */
    @PostMapping("/register")
    public Result<Void> register(@RequestParam String phone,
                                 @RequestParam String code,
                                 @RequestParam String password) {
        userService.register(phone, code, password);
        return Result.success();
    }

    /**
     * 查询用户详情
     * GET /api/user/1
     */
    @GetMapping("/{id}")
    public Result<User> getById(@PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    /**
     * 密码登录，返回 {token, user}
     * POST /api/user/login
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestParam String phone,
                                             @RequestParam String password) {
        User user = userService.login(phone, password);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createToken(user.getId(), user.getRole()));
        data.put("user", user);
        return Result.success(data);
    }

    /**
     * 退出登录（JWT 无状态，客户端丢弃 token 即可）
     * POST /api/user/logout
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.success();
    }

    /**
     * 当前登录用户（从 token 解析，不接受前端传 userId）
     * GET /api/user/me
     */
    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", UserContext.requireUserId());
        data.put("role", UserContext.getRole());
        return Result.success(data);
    }

    /**
     * 修改密码（需要先调 /api/user/sms 发验证码）
     * POST /api/user/password
     */
    @PostMapping("/password")
    public Result<Void> changePassword(@RequestParam String phone,
                                       @RequestParam String code,
                                       @RequestParam String newPassword) {
        userService.changePassword(UserContext.requireUserId(), phone, code, newPassword);
        return Result.success();
    }

    /**
     * 提交讲师申请（学员，身份取自 token）
     * POST /api/user/apply-teacher
     * body 为讲师信息：{"name":"张三","title":"...","intro":"...","specialties":"[\"Redis\"]"}
     */
    @PostMapping("/apply-teacher")
    public Result<Void> applyTeacher(@RequestBody CourseTeacher apply) {
        teacherApplyService.apply(UserContext.requireUserId(), apply);
        return Result.success();
    }

    /**
     * 查自己的讲师申请状态
     * GET /api/user/apply-teacher/status
     */
    @GetMapping("/apply-teacher/status")
    public Result<CourseTeacher> applyStatus() {
        return Result.success(teacherApplyService.getMyApply(UserContext.requireUserId()));
    }
}
