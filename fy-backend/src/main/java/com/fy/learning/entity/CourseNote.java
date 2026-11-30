package com.fy.learning.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程笔记（对应 course_note 表）
 */
@Data
@TableName("course_note")
public class CourseNote {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 */
    private Long userId;

    /** 课程 */
    private Long courseId;

    /** 小节（可选） */
    private Long sectionId;

    /** 笔记内容 */
    private String content;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
