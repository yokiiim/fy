package com.fy.teacher.controller;

import com.fy.common.result.Result;
import com.fy.course.entity.Course;
import com.fy.teacher.service.TeacherService;
import com.fy.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/**
 * 讲师工作台（路径 /api/teacher/**）
 * 拦截器校验 JWT 中 role=3（讲师）
 * teacherId 直接取拦截器注入的 currentUserId，讲师只能看自己的数据
 */
@RestController
@RequestMapping("/api/teacher")
public class TeacherController {

    @Autowired
    private TeacherService teacherService;

    /**
     * 我的课程
     * GET /api/teacher/courses
     */
    @GetMapping("/courses")
    public Result<List<Course>> myCourses(HttpServletRequest request) {
        Long teacherId = (Long) request.getAttribute("currentUserId");
        return Result.success(teacherService.myCourses(teacherId));
    }

    /**
     * 我的学员
     * GET /api/teacher/students
     */
    @GetMapping("/students")
    public Result<List<User>> myStudents(HttpServletRequest request) {
        Long teacherId = (Long) request.getAttribute("currentUserId");
        return Result.success(teacherService.myStudents(teacherId));
    }

    /**
     * 学员学习进度统计（按课程）
     * GET /api/teacher/students/progress?courseId=1
     */
    @GetMapping("/students/progress")
    public Result<List<Map<String, Object>>> studentProgress(@RequestParam Long courseId) {
        return Result.success(teacherService.studentProgress(courseId));
    }

    /**
     * 考试成绩分析（按课程）
     * GET /api/teacher/exam/analysis?courseId=1
     */
    @GetMapping("/exam/analysis")
    public Result<Map<String, Object>> examAnalysis(@RequestParam Long courseId) {
        return Result.success(teacherService.examAnalysis(courseId));
    }
}
