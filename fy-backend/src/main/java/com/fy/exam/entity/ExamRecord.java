package com.fy.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 考试记录（对应 exam_record 表）
 */
@Data
@TableName("exam_record")
public class ExamRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程 ID */
    private Long courseId;

    /** 考生 ID */
    private Long userId;

    /** 得分 */
    private BigDecimal score;

    /** 是否通过：0-否 1-是 */
    private Integer passed;

    /** 作答明细（JSON 字符串） */
    private String answers;

    /** 交卷时间 */
    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
