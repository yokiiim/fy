package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习提醒分组实验登记（对应 ai_remind_assignment）
 *
 * 同一用户同一天只登记一次：TREATMENT 发提醒，CONTROL 不发。
 * 日报按 group_code 汇总 task_count / completed_count，用于评估提醒的增量效果。
 */
@Data
@TableName("ai_remind_assignment")
public class AiRemindAssignment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 实验日期 */
    private LocalDate assignDate;

    /** TREATMENT / CONTROL */
    private String groupCode;

    private Integer planCount;

    /** 当日待完成任务总数 */
    private Integer taskCount;

    /** 当日实际完成数，日报回填 */
    private Integer completedCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
