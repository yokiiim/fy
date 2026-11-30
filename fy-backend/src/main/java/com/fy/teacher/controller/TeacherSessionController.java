package com.fy.teacher.controller;

import com.fy.common.result.Result;
import com.fy.course.entity.CourseSession;
import com.fy.course.service.CourseSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 讲师端线下场次接口（路径 /api/teacher/**，拦截器要求 role=3）
 * currentUserId 由 AdminInterceptor 注入
 */
@RestController
@RequestMapping("/api/teacher")
public class TeacherSessionController {

    @Autowired
    private CourseSessionService sessionService;

    /**
     * 讲师创建场次（只能给自己的线下课程）
     * POST /api/teacher/sessions
     * body: {"courseId":1,"title":"第1期","address":"xxx","startTime":"2026-12-01T09:00:00","capacity":20}
     */
    @PostMapping("/sessions")
    public Result<Void> create(@RequestAttribute("currentUserId") Long userId,
                               @RequestBody CourseSession session) {
        sessionService.create(userId, session);
        return Result.success();
    }

    /**
     * 讲师查看某场次的报名名单
     * GET /api/teacher/sessions/1/enrolls
     */
    @GetMapping("/sessions/{id}/enrolls")
    public Result<List<Map<String, Object>>> enrolls(@PathVariable Long id) {
        return Result.success(sessionService.enrollList(id));
    }
}
