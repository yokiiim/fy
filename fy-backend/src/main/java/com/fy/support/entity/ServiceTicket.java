package com.fy.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客服工单（service_ticket）
 */
@Data
@TableName("service_ticket")
public class ServiceTicket {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 对外展示的工单编号 */
    private String ticketNo;

    private Long userId;

    /** 关联 AI 会话，客服可据此查看上下文 */
    private String sessionId;

    private Long orderId;

    /** REFUND / INVOICE / EXAM / ACCOUNT / OTHER */
    private String category;

    private String title;

    /** 1-AI转人工 2-用户主动 3-后台代建 */
    private Integer source;

    /** 1-低 2-中 3-高 */
    private Integer priority;

    /** 1-待处理 2-处理中 3-待用户补充 4-已解决 5-已关闭 */
    private Integer status;

    private Long assigneeId;

    private LocalDateTime firstReplyAt;

    private LocalDateTime resolvedAt;

    private Integer satisfaction;

    private String remark;

    private LocalDateTime lastMessageAt;

    /** 最后一条消息发送方：1-用户 2-客服 3-系统；用于计算「待我回复」 */
    private Integer lastSenderType;

    private Long creater;

    private Long updater;

    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
