package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 讲师实体（对应 course_teacher 表）
 * 承载讲师信息 + 入驻审核状态
 */
@Data
@TableName("course_teacher")
public class CourseTeacher {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联 user_info.id（讲师对应的账号） */
    private Long userId;

    /** 讲师名（对外展示） */
    private String name;

    /** 讲师头衔 */
    private String title;

    /** 形象照 */
    private String photo;

    /** 擅长领域（JSON 字符串，如 ["Redis","微服务"]） */
    private String specialties;

    /** 从业年限 */
    private Integer yearsExp;

    /** 资质证明 */
    private String certificate;

    /** 讲师简介 */
    private String intro;

    /** 入驻审核：0-待审核 1-通过 2-拒绝 */
    private Integer auditStatus;

    /** 拒绝原因 */
    private String rejectReason;

    /** 综合评分 */
    private BigDecimal avgScore;

    /** 开课数 */
    private Integer courseCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
