package com.fy.course.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.course.service.CourseRatingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 课程评分接口（路径 /api/course/**）
 * 评分人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/course")
public class CourseRatingController {

    @Autowired
    private CourseRatingService ratingService;

    /**
     * 评分 / 改分
     * POST /api/course/1/rating
     * body: {"score":5}
     */
    @PostMapping("/{courseId}/rating")
    public Result<Void> rate(@PathVariable Long courseId,
                             @RequestBody Map<String, Object> body) {
        Integer score = ((Number) body.get("score")).intValue();
        ratingService.rate(UserContext.requireUserId(), courseId, score);
        return Result.success();
    }

    /**
     * 评分汇总：总分 + 1~5 星人数分布
     * GET /api/course/1/rating/summary
     */
    @GetMapping("/{courseId}/rating/summary")
    public Result<Map<String, Object>> summary(@PathVariable Long courseId) {
        return Result.success(ratingService.summary(courseId));
    }
}
