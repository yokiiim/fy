package com.fy.learning.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 结业证书（对应 course_certificate 表）
 * 学员考试及格后发证，user_id + course_id 唯一
 */
@Data
@TableName("course_certificate")
public class CourseCertificate {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 */
    private Long userId;

    /** 课程 */
    private Long courseId;

    /** 证书编号 */
    private String certNo;

    /** 结业考试成绩 */
    private BigDecimal score;

    /** 发证时间 */
    private LocalDateTime issueTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
