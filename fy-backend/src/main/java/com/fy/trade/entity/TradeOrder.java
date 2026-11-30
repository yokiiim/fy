package com.fy.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单主表（对应 trade_order 表）
 * 课程订单与服务订单共用，靠 order_type 区分
 */
@Data
@TableName("trade_order")
public class TradeOrder {

    /**
     * 订单 ID（雪花，手动生成）
     * 雪花 ID 为 19 位，超出 JavaScript 安全整数范围，序列化为字符串避免前端精度丢失
     */
    @TableId(type = IdType.INPUT)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /** 下单人 */
    private Long userId;

    /** 订单类型：1-课程订单 2-服务订单 */
    private Integer orderType;

    /** 状态：1-待支付 2-已支付 3-已关闭 4-已完成 5-已退款 6-退款中 */
    private Integer status;

    /** 订单总额（分） */
    private Integer totalAmount;

    /** 实付金额（分） */
    private Integer realAmount;

    /** 优惠金额（分） */
    private Integer discountAmount;

    /** 使用的优惠券 ID（JSON 字符串） */
    private String couponIds;

    /** 支付渠道 */
    private String payChannel;

    private LocalDateTime payTime;

    private LocalDateTime closeTime;

    private LocalDateTime finishTime;

    /** 状态备注 */
    private String message;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 课程 ID（来自订单明细，非表字段） */
    @TableField(exist = false)
    private Long courseId;

    /** 课程名称（来自订单明细，非表字段） */
    @TableField(exist = false)
    private String courseName;

    /** 课程封面（来自订单明细，非表字段） */
    @TableField(exist = false)
    private String courseCover;

    /** 下单人昵称（来自用户表，非表字段，管理端列表展示用） */
    @TableField(exist = false)
    private String userName;

    /** 下单人手机号（来自用户表，非表字段，管理端列表展示用） */
    @TableField(exist = false)
    private String userPhone;

    @TableLogic
    private Integer deleted;
}
