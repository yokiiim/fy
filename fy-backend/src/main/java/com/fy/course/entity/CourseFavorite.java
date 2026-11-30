package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程收藏（对应 course_favorite 表）
 * user_id + course_id 唯一
 */
@Data
@TableName("course_favorite")
public class CourseFavorite {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
