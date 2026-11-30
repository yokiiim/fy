package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 线下场次报名（对应 course_session_enroll 表）
 * session_id + user_id 唯一，防重复报名
 */
@Data
@TableName("course_session_enroll")
public class CourseSessionEnroll {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 场次 */
    private Long sessionId;

    /** 课程 */
    private Long courseId;

    /** 报名学员 */
    private Long userId;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
