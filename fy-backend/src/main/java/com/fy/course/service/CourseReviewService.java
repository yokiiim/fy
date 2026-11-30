package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.course.entity.CourseReview;
import com.fy.course.entity.CourseReviewVote;
import com.fy.course.mapper.CourseReviewMapper;
import com.fy.course.mapper.CourseReviewVoteMapper;
import com.fy.message.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 课程评论服务：顶级评论 + 回复（两级评论树）
 * 回复成功后给被回复人发站内消息（联动通知）
 */
@Service
public class CourseReviewService {

    @Autowired
    private CourseReviewMapper reviewMapper;

    @Autowired
    private CourseReviewVoteMapper voteMapper;

    @Autowired
    private MessageService messageService;

    /**
     * 某课程的顶级评论分页（parent_id=0，只显示 status=1）
     */
    public Page<CourseReview> pageTopReviews(Long courseId, int pageNum, int pageSize) {
        Page<CourseReview> page = new Page<>(pageNum, pageSize);
        return reviewMapper.selectPage(page, new LambdaQueryWrapper<CourseReview>()
                .eq(CourseReview::getCourseId, courseId)
                .eq(CourseReview::getParentId, 0L)
                .eq(CourseReview::getStatus, 1)
                .orderByDesc(CourseReview::getCreateTime));
    }

    /**
     * 某条顶级评论下的所有回复（按时间正序）
     */
    public List<CourseReview> listReplies(Long reviewId) {
        return reviewMapper.selectList(new LambdaQueryWrapper<CourseReview>()
                .eq(CourseReview::getParentId, reviewId)
                .eq(CourseReview::getStatus, 1)
                .orderByAsc(CourseReview::getCreateTime));
    }

    /**
     * 发表顶级评论
     */
    public void addReview(Long userId, Long courseId, Integer score, String content) {
        if (content == null || content.trim().isEmpty()) {
            throw new BizException("评论内容不能为空");
        }
        CourseReview review = new CourseReview();
        review.setUserId(userId);
        review.setCourseId(courseId);
        review.setScore(score);
        review.setContent(content);
        review.setParentId(0L);
        review.setLikeCount(0);
        review.setStatus(1);
        reviewMapper.insert(review);
    }

    /**
     * 回复某条评论（reply_user_id 自动填被回复人）
     * 回复后给被回复人发一条「评论回复」消息
     */
    public void reply(Long userId, Long reviewId, String content) {
        if (content == null || content.trim().isEmpty()) {
            throw new BizException("回复内容不能为空");
        }
        CourseReview parent = reviewMapper.selectById(reviewId);
        if (parent == null) {
            throw new BizException("被回复的评论不存在");
        }

        // 两级评论模型：回复"某条回复"时，统一挂到它的顶级评论下，避免产生第三层不可见数据
        Long topId = parent.getParentId() != null && parent.getParentId() != 0
                ? parent.getParentId()
                : parent.getId();

        CourseReview reply = new CourseReview();
        reply.setUserId(userId);
        reply.setCourseId(parent.getCourseId());
        reply.setScore(null);
        reply.setContent(content);
        reply.setParentId(topId);
        reply.setReplyUserId(parent.getUserId());
        reply.setLikeCount(0);
        reply.setStatus(1);
        reviewMapper.insert(reply);

        // 联动通知：给被回复人发消息
        messageService.send(userId, parent.getUserId(), 2,
                "评论被回复", "有人在课程评论下回复了你：" + content);
    }

    /**
     * 点赞 / 点踩（type=1 赞，0 踩）
     * 重复调用同类型 = 取消；调用不同类型 = 切换
     */
    public void vote(Long userId, Long reviewId, Integer type) {
        if (type == null || (type != 0 && type != 1)) {
            throw new BizException("type 只能是 0（点踩）或 1（点赞）");
        }
        CourseReview review = reviewMapper.selectById(reviewId);
        if (review == null) {
            throw new BizException("评论不存在");
        }

        CourseReviewVote existing = voteMapper.selectOne(new LambdaQueryWrapper<CourseReviewVote>()
                .eq(CourseReviewVote::getReviewId, reviewId)
                .eq(CourseReviewVote::getUserId, userId));

        int like = review.getLikeCount() == null ? 0 : review.getLikeCount();
        int dislike = review.getDislikeCount() == null ? 0 : review.getDislikeCount();

        if (existing == null) {
            // 首次投票
            CourseReviewVote vote = new CourseReviewVote();
            vote.setReviewId(reviewId);
            vote.setUserId(userId);
            vote.setType(type);
            voteMapper.insert(vote);
            if (type == 1) like++; else dislike++;
        } else if (existing.getType().equals(type)) {
            // 重复同类型 -> 取消
            voteMapper.deleteById(existing.getId());
            if (type == 1) like--; else dislike--;
        } else {
            // 切换类型
            existing.setType(type);
            voteMapper.updateById(existing);
            if (type == 1) { like++; dislike--; } else { like--; dislike++; }
        }

        review.setLikeCount(like);
        review.setDislikeCount(dislike);
        reviewMapper.updateById(review);
    }
}
