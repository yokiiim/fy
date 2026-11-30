package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * AI 学习计划（对应 ai_learning_plan）
 */
@Data
@TableName("ai_learning_plan")
public class AiLearningPlan {

    /** 雪花 ID，序列化给前端时按字符串处理 */
    @TableId(type = IdType.INPUT)
    private Long id;

    private Long userId;

    private Long courseId;

    private String title;

    /** 计划天数 */
    private Integer days;

    /** 每天学习分钟数 */
    private Integer dailyMinutes;

    private LocalDate startDate;

    /** 1-进行中 2-已完成 3-已放弃 */
    private Integer status;

    /** 当前推进到第几天，P4-2 断点续跑使用 */
    private Integer cursorDay;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
