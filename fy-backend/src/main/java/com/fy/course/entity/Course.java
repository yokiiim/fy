package com.fy.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程实体（对应 course_info 表）
 */
@Data
@TableName("course_info")
public class Course {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程名称 */
    private String name;

    /** 封面图 */
    private String cover;

    /** 价格（分） */
    private Integer price;

    /** 课程简介 */
    private String intro;

    /** 讲师 ID */
    private Long teacherId;

    /** 课程类型：1-直播课 2-录播课（线上课程的细分） */
    private Integer courseType;

    /** 授课方式：1-线上 2-线下 */
    private Integer courseMode;

    /** 一级分类 ID */
    private Long firstCateId;

    /** 二级分类 ID */
    private Long secondCateId;

    /** 三级分类 ID */
    private Long thirdCateId;

    /** 是否免费：0-付费 1-免费 */
    private Integer isFree;

    /** 学习人数 */
    private Integer studentCount;

    /** 状态：1-待上架 2-已上架 3-下架 4-已完结 */
    private Integer status;

    /** 购买开始时间 */
    private LocalDateTime purchaseStart;

    /** 购买截止时间 */
    private LocalDateTime purchaseEnd;

    /** 总节数 */
    private Integer sectionNum;

    /** 总时长（秒） */
    private Integer mediaDuration;

    /** 学习有效期（月），NULL=永久 */
    private Integer validDuration;

    /** 评价得分（45=4.5星） */
    private Integer score;

    /** 结业证书名称 */
    private String certName;

    /** 结业证书说明 */
    private String certDesc;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
