package com.fy.course.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.course.entity.CourseSession;
import com.fy.course.service.CourseSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 线下场次接口（路径 /api/course/**）
 * 报名人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/course")
public class CourseSessionController {

    @Autowired
    private CourseSessionService sessionService;

    /**
     * 某课程的场次列表
     * GET /api/course/1/sessions
     */
    @GetMapping("/{courseId}/sessions")
    public Result<List<CourseSession>> sessions(@PathVariable Long courseId) {
        return Result.success(sessionService.listByCourse(courseId));
    }

    /**
     * 当前用户已报名的场次 ID 列表
     * GET /api/course/sessions/enrolled?courseId=9
     */
    @GetMapping("/sessions/enrolled")
    public Result<List<Long>> enrolled(@RequestParam(required = false) Long courseId) {
        return Result.success(sessionService.myEnrolledSessionIds(UserContext.requireUserId(), courseId));
    }

    /**
     * 报名某一场次
     * POST /api/course/sessions/1/enroll
     */
    @PostMapping("/sessions/{id}/enroll")
    public Result<Void> enroll(@PathVariable Long id) {
        sessionService.enroll(UserContext.requireUserId(), id);
        return Result.success();
    }
}
