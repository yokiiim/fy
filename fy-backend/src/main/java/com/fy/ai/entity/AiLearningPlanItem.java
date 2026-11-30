package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 学习计划每日任务（对应 ai_learning_plan_item）
 */
@Data
@TableName("ai_learning_plan_item")
public class AiLearningPlanItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    /** 第几天，从 1 开始 */
    private Integer dayIndex;

    /** 课程小节 ID（course_catalogue.id） */
    private Long sectionId;

    private String sectionName;

    /** 该小节建议学习分钟数 */
    private Integer targetMinutes;

    /** 0-未完成 1-已完成 */
    private Integer status;

    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
