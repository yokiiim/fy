package com.fy.course.vo;

import lombok.Data;

import java.util.List;

/**
 * 课程目录树节点（章/小节）
 * 不直接暴露 media_url，前端用 id 调视频接口播放
 */
@Data
public class CourseCatalogueVO {

    /** 小节/章 ID */
    private Long id;

    /** 名称 */
    private String name;

    /** 1-章 2-小节 */
    private Integer cataType;

    /** 父级ID */
    private Long parentId;

    /** 时长（秒） */
    private Integer duration;

    /** 是否免费试看：0-否 1-是 */
    private Integer free;

    /** 排序 */
    private Integer sort;

    /** 子节点（章下的小节） */
    private List<CourseCatalogueVO> children;
}
