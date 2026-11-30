package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论投票明细（对应 course_review_vote 表）
 * review_id + user_id 唯一，type=1 赞 / 0 踩，取消投票即物理删除
 */
@Data
@TableName("course_review_vote")
public class CourseReviewVote {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 评论ID */
    private Long reviewId;

    /** 投票人 */
    private Long userId;

    /** 1-赞 0-踩 */
    private Integer type;

    private LocalDateTime createTime;
}
