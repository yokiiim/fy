package com.fy.homework.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.homework.entity.Homework;
import com.fy.homework.entity.HomeworkSubmission;
import com.fy.homework.service.HomeworkService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 学员端作业接口（路径 /api/learning/homework/**）
 * 学员身份统一取自 JWT。
 */
@RestController
@RequestMapping("/api/learning/homework")
public class LearningHomeworkController {

    @Autowired
    private HomeworkService homeworkService;

    /**
     * 某课程的作业列表
     * GET /api/learning/homework?courseId=1
     */
    @GetMapping
    public Result<List<Homework>> list(@RequestParam Long courseId) {
        return Result.success(homeworkService.listHomework(courseId));
    }

    /**
     * 我在该课程下的作业提交记录（含批改结果）
     * GET /api/learning/homework/my?courseId=1
     */
    @GetMapping("/my")
    public Result<List<HomeworkSubmission>> my(@RequestParam Long courseId) {
        return Result.success(homeworkService.mySubmissions(courseId, UserContext.requireUserId()));
    }

    /**
     * 提交作业
     * POST /api/learning/homework/1/submit
     * body: {"content":"我的作业内容"}
     */
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id,
                               @RequestBody Map<String, Object> body) {
        String content = (String) body.get("content");
        homeworkService.submit(id, UserContext.requireUserId(), content);
        return Result.success();
    }
}
