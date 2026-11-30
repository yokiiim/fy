package com.fy.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 支付流水（对应 trade_pay_order 表）
 */
@Data
@TableName("trade_pay_order")
public class TradePayOrder {

    /** 支付流水号（雪花，手动生成） */
    @TableId(type = IdType.INPUT)
    private Long id;

    /** 业务订单 ID */
    private Long bizOrderNo;

    /** 支付渠道 */
    private String bizPayChannel;

    /** 退款单号 */
    private Long bizRefundNo;

    /** 支付金额（分） */
    private Integer amount;

    /** 状态：1-待提交 2-待支付 3-成功 4-失败 5-已关闭 */
    private Integer status;

    private LocalDateTime paySuccessTime;

    /** 渠道返回码 */
    private String resultCode;

    /** 渠道返回信息 */
    private String resultMsg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
