package com.fy.homework.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 作业提交（对应 homework_submission 表）
 */
@Data
@TableName("homework_submission")
public class HomeworkSubmission {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 作业ID */
    private Long homeworkId;

    /** 提交学员 */
    private Long userId;

    /** 作业内容 */
    private String content;

    /** 状态：0-待批改 1-已批改 */
    private Integer status;

    /** 得分 */
    private BigDecimal score;

    /** 教师评语 */
    private String comment;

    /** 提交时间 */
    private LocalDateTime submitTime;

    /** 批改时间 */
    private LocalDateTime reviewTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
