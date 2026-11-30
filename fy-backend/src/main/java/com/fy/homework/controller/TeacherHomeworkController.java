package com.fy.homework.controller;

import com.fy.common.result.Result;
import com.fy.homework.entity.HomeworkSubmission;
import com.fy.homework.service.HomeworkService;
import com.fy.teacher.service.TeacherService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 讲师端作业接口（路径 /api/teacher/homework/**）
 * 拦截器校验 JWT 中 role=3（讲师）
 * 归属校验：讲师只能操作自己课程下的作业；超级管理员(role=0)放行
 */
@RestController
@RequestMapping("/api/teacher/homework")
public class TeacherHomeworkController {

    @Autowired
    private HomeworkService homeworkService;

    @Autowired
    private TeacherService teacherService;

    /**
     * 布置作业
     * POST /api/teacher/homework
     * body: {"courseId":1,"title":"第一章作业","content":"完成练习题","deadline":"2026-12-01 23:59:59"}
     */
    @PostMapping
    public Result<Void> create(@RequestBody Map<String, Object> body,
                               HttpServletRequest request) {
        Long courseId = ((Number) body.get("courseId")).longValue();
        checkCourseOwner(request, courseId);
        String title = (String) body.get("title");
        String content = (String) body.get("content");
        String deadline = (String) body.get("deadline");
        homeworkService.createHomework(courseId, title, content, deadline);
        return Result.success();
    }

    /**
     * 某作业的提交列表
     * GET /api/teacher/homework/1/submissions
     */
    @GetMapping("/{id}/submissions")
    public Result<List<HomeworkSubmission>> submissions(@PathVariable Long id,
                                                        HttpServletRequest request) {
        checkCourseOwner(request, homeworkService.courseIdOfHomework(id));
        return Result.success(homeworkService.listSubmissions(id));
    }

    /**
     * 批改作业
     * POST /api/teacher/homework/submissions/1/review?score=90&comment=不错
     */
    @PostMapping("/submissions/{id}/review")
    public Result<Void> review(@PathVariable Long id,
                               @RequestParam BigDecimal score,
                               @RequestParam(required = false) String comment,
                               HttpServletRequest request) {
        checkCourseOwner(request, homeworkService.courseIdOfSubmission(id));
        homeworkService.review(id, score, comment);
        return Result.success();
    }

    /**
     * 校验当前讲师是否为该课程所属讲师，超管直接放行
     */
    private void checkCourseOwner(HttpServletRequest request, Long courseId) {
        Object roleAttr = request.getAttribute("currentUserRole");
        if (roleAttr instanceof Integer role && role == 0) {
            return;
        }
        Long userId = (Long) request.getAttribute("currentUserId");
        teacherService.assertCourseOwner(userId, courseId);
    }
}
