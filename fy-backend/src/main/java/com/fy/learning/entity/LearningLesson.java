package com.fy.learning.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学员课表（对应 learning_lesson 表）
 * 支付成功后预生成，表示「该学员可以学习哪些小节」
 */
@Data
@TableName("learning_lesson")
public class LearningLesson {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程 ID */
    private Long courseId;

    /** 小节 ID */
    private Long sectionId;

    /** 学员 ID */
    private Long userId;

    /** 是否已学：0-否 1-是 */
    private Integer learned;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
