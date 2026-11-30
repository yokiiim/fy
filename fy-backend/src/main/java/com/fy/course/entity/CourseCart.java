package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程购物车（对应 course_cart 表）
 * user_id + course_id 唯一
 */
@Data
@TableName("course_cart")
public class CourseCart {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
