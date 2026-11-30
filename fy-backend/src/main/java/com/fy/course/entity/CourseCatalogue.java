package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程目录（对应 course_catalogue 表）
 * 章和小节共用一张表，用 cata_type 区分；小节的 media_url 指向视频文件名
 */
@Data
@TableName("course_catalogue")
public class CourseCatalogue {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属课程 */
    private Long courseId;

    /** 草稿ID */
    private Long draftId;

    /** 章节名 */
    private String name;

    /** 类型：1-章 2-小节 */
    private Integer cataType;

    /** 父级，顶级为 0（小节挂在章下） */
    private Long parentId;

    /** 媒体资源ID */
    private Long mediaId;

    /** 媒体URL（视频文件名，如 lesson1.mp4） */
    private String mediaUrl;

    /** 时长（秒） */
    private Integer duration;

    /** 是否免费试看：0-否 1-是 */
    private Integer free;

    /** 排序 */
    private Integer sort;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
