package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程评价/评论（对应 course_review 表）
 * 支持两级评论：parent_id=0 为顶级评论，>0 为回复（平铺在顶级评论下）
 */
@Data
@TableName("course_review")
public class CourseReview {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 评论人 */
    private Long userId;

    /** 课程 */
    private Long courseId;

    /** 评分 1~5（顶级评论填写，回复为 null） */
    private Integer score;

    /** 评论内容 */
    private String content;

    /** 父评论ID：0=顶级评论，>0=回复 */
    private Long parentId;

    /** 被回复人ID（回复时填写） */
    private Long replyUserId;

    /** 点赞数 */
    private Integer likeCount;

    /** 点踩数 */
    private Integer dislikeCount;

    /** 状态：0-隐藏 1-显示 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
