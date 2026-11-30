package com.fy.learning.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.entity.LearningRecord;
import com.fy.learning.service.LearningService;
import com.fy.learning.service.SignService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习接口
 * 学员身份统一取自 JWT。
 */
@RestController
@RequestMapping("/api/learning")
public class LearningController {

    @Autowired
    private LearningService learningService;

    @Autowired
    private SignService signService;

    /**
     * 我的课表
     * GET /api/learning/lessons?courseId=1
     */
    @GetMapping("/lessons")
    public Result<List<LearningLesson>> lessons(@RequestParam Long courseId) {
        return Result.success(learningService.myLessons(UserContext.requireUserId(), courseId));
    }

    /**
     * 我的已购课程（含学习进度统计）
     * GET /api/learning/my-courses
     */
    @GetMapping("/my-courses")
    public Result<List<Map<String, Object>>> myCourses() {
        return Result.success(learningService.myCourses(UserContext.requireUserId()));
    }

    /**
     * 学习进度
     * GET /api/learning/progress?courseId=1
     */
    @GetMapping("/progress")
    public Result<List<LearningRecord>> progress(@RequestParam Long courseId) {
        return Result.success(learningService.progress(UserContext.requireUserId(), courseId));
    }

    /**
     * 上报学习进度
     * POST /api/learning/record?courseId=1&sectionId=1&moment=300&finished=true
     */
    @PostMapping("/record")
    public Result<Void> record(@RequestParam Long courseId,
                               @RequestParam Long sectionId,
                               @RequestParam(defaultValue = "0") Integer moment,
                               @RequestParam(defaultValue = "false") boolean finished) {
        learningService.recordProgress(UserContext.requireUserId(), courseId, sectionId, moment, finished);
        return Result.success();
    }

    /**
     * 今日签到（Bitmap，不建表）
     * POST /api/learning/sign
     */
    @PostMapping("/sign")
    public Result<Map<String, Object>> sign() {
        boolean firstTime = signService.sign(UserContext.requireUserId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("signed", true);
        data.put("firstTimeToday", firstTime);
        data.put("message", firstTime ? "签到成功" : "今天已经签过了");
        return Result.success(data);
    }

    /**
     * 查询某月签到情况（month 不传查当月）
     * GET /api/learning/sign?month=2026-11
     */
    @GetMapping("/sign")
    public Result<Map<String, Object>> signMonth(@RequestParam(required = false) String month) {
        YearMonth target = (month == null || month.isBlank()) ? YearMonth.now() : YearMonth.parse(month);
        return Result.success(signService.monthSign(UserContext.requireUserId(), target));
    }
}
