package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程小节正文（对应 course_content 表），RAG 知识库的主要语料来源
 */
@Data
@TableName("course_content")
public class CourseContent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属小节 ID（course_catalogue.id） */
    private Long cataId;

    /** 草稿 ID */
    private Long draftId;

    /** 正文（富文本） */
    private String content;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
