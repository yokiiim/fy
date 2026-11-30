package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程评分（对应 course_rating 表）
 * course_id + user_id 唯一，每人每门课只能评一次，可改分
 */
@Data
@TableName("course_rating")
public class CourseRating {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程 */
    private Long courseId;

    /** 评分学员 */
    private Long userId;

    /** 评分 1~5 星 */
    private Integer score;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
