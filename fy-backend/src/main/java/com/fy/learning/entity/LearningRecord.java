package com.fy.learning.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学习进度（对应 learning_record 表）
 * 记录学员在某小节看到第几秒（断点续播）
 */
@Data
@TableName("learning_record")
public class LearningRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 ID */
    private Long userId;

    /** 课程 ID */
    private Long courseId;

    /** 小节 ID */
    private Long sectionId;

    /** 已观看秒数（断点续播） */
    private Integer moment;

    /** 是否看完：0-否 1-是 */
    private Integer finished;

    /** 完成时间 */
    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
