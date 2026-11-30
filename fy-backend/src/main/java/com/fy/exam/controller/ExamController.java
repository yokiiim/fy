package com.fy.exam.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.exam.dto.ExamSubmitResult;
import com.fy.exam.entity.ExamQuestion;
import com.fy.exam.entity.ExamRecord;
import com.fy.exam.service.ExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 考试接口
 * 考生身份统一取自 JWT。
 */
@RestController
@RequestMapping("/api/exam")
public class ExamController {

    @Autowired
    private ExamService examService;

    /**
     * 随机抽题
     * GET /api/exam/questions?courseId=1&count=5
     */
    @GetMapping("/questions")
    public Result<List<ExamQuestion>> questions(@RequestParam Long courseId,
                                                @RequestParam(defaultValue = "10") int count) {
        return Result.success(examService.listQuestions(courseId, count));
    }

    /**
     * 提交考试（body 为 JSON：{"1":"A","2":"BCD",...}）
     * POST /api/exam/submit?courseId=1
     */
    @PostMapping("/submit")
    public Result<ExamSubmitResult> submit(@RequestParam Long courseId,
                                           @RequestBody Map<Long, String> answers) {
        return Result.success(examService.submit(courseId, UserContext.requireUserId(), answers));
    }

    /**
     * 查单条考试记录
     * GET /api/exam/record/1
     */
    @GetMapping("/record/{recordId}")
    public Result<ExamRecord> record(@PathVariable Long recordId) {
        return Result.success(examService.getRecord(recordId));
    }

    /**
     * 查当前用户所有考试历史（按交卷时间倒序）
     * GET /api/exam/records
     */
    @GetMapping("/records")
    public Result<List<ExamRecord>> records() {
        return Result.success(examService.listRecordsByUser(UserContext.requireUserId()));
    }

    /**
     * 查当前用户某门课最近一次考试
     * GET /api/exam/records/latest?courseId=1
     */
    @GetMapping("/records/latest")
    public Result<ExamRecord> latest(@RequestParam Long courseId) {
        return Result.success(examService.getLatestRecord(UserContext.requireUserId(), courseId));
    }
}
