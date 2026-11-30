package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 线下课程场次（对应 course_session 表）
 * 一门线下课程可开多场，各自有地址、时间、容量
 */
@Data
@TableName("course_session")
public class CourseSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程 */
    private Long courseId;

    /** 场次名（如 第1期 / 周六班） */
    private String title;

    /** 上课地址 */
    private String address;

    /** 开始时间 */
    private LocalDateTime startTime;

    /** 结束时间 */
    private LocalDateTime endTime;

    /** 人数上限（0=不限） */
    private Integer capacity;

    /** 已报名人数 */
    private Integer enrolled;

    /** 1-报名中 2-已满 3-已结束 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
