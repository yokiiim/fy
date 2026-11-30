package com.fy.course.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.course.entity.CourseReview;
import com.fy.course.service.CourseReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 课程评论接口（路径 /api/course/**）
 * 评论人 / 回复人 / 投票人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/course")
public class CourseReviewController {

    @Autowired
    private CourseReviewService reviewService;

    /**
     * 顶级评论分页
     * GET /api/course/1/reviews?pageNum=1&pageSize=10
     */
    @GetMapping("/{courseId}/reviews")
    public Result<Page<CourseReview>> topReviews(@PathVariable Long courseId,
                                                 @RequestParam(defaultValue = "1") int pageNum,
                                                 @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(reviewService.pageTopReviews(courseId, pageNum, pageSize));
    }

    /**
     * 某条评论的回复列表
     * GET /api/course/reviews/1/replies
     */
    @GetMapping("/reviews/{reviewId}/replies")
    public Result<List<CourseReview>> replies(@PathVariable Long reviewId) {
        return Result.success(reviewService.listReplies(reviewId));
    }

    /**
     * 发表评论
     * POST /api/course/1/reviews
     * body: {"score":5,"content":"课程讲得很好"}
     */
    @PostMapping("/{courseId}/reviews")
    public Result<Void> addReview(@PathVariable Long courseId,
                                  @RequestBody Map<String, Object> body) {
        Integer score = body.get("score") == null ? null : ((Number) body.get("score")).intValue();
        String content = (String) body.get("content");
        reviewService.addReview(UserContext.requireUserId(), courseId, score, content);
        return Result.success();
    }

    /**
     * 回复评论
     * POST /api/course/reviews/1/reply
     * body: {"content":"感谢，有帮助"}
     */
    @PostMapping("/reviews/{reviewId}/reply")
    public Result<Void> reply(@PathVariable Long reviewId,
                              @RequestBody Map<String, Object> body) {
        String content = (String) body.get("content");
        reviewService.reply(UserContext.requireUserId(), reviewId, content);
        return Result.success();
    }

    /**
     * 点赞/点踩（type=1 赞，0 踩；重复调用同类型=取消，不同类型=切换）
     * POST /api/course/reviews/1/vote?type=1
     */
    @PostMapping("/reviews/{reviewId}/vote")
    public Result<Void> vote(@PathVariable Long reviewId,
                             @RequestParam Integer type) {
        reviewService.vote(UserContext.requireUserId(), reviewId, type);
        return Result.success();
    }
}
