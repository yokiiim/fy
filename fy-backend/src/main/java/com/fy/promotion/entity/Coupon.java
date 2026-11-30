package com.fy.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 优惠券模板（对应 coupon 表）
 */
@Data
@TableName("coupon")
public class Coupon {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 券名 */
    private String name;

    /** 1-满减 2-折扣 */
    private Integer type;

    /** 使用门槛（分） */
    private Integer threshold;

    /** 满减金额(分) / 折扣(85=8.5折) */
    private Integer amount;

    /** 发行总量 */
    private Integer totalCount;

    /** 已领取数 */
    private Integer receiveCount;

    /** 生效时间 */
    private LocalDateTime validStart;

    /** 失效时间 */
    private LocalDateTime validEnd;

    /** 0-停用 1-启用 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
