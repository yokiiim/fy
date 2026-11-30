package com.fy.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单明细（对应 trade_order_detail 表）
 * 保存下单时的商品快照，课程改价不影响历史订单
 */
@Data
@TableName("trade_order_detail")
public class TradeOrderDetail {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订单 ID */
    private Long orderId;

    /** 下单人 */
    private Long userId;

    /** 商品类型：1-课程 2-服务 */
    private Integer itemType;

    /** 课程 ID / 服务 ID */
    private Long itemId;

    /** 商品名称快照 */
    private String itemName;

    /** 封面快照 */
    private String itemCoverUrl;

    /** 单价（分） */
    private Integer price;

    /** 本条目优惠（分） */
    private Integer discountAmount;

    /** 本条目实付（分） */
    private Integer realPayAmount;

    /** 退款状态 */
    private Integer refundStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
