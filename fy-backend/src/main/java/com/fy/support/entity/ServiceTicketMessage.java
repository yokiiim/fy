package com.fy.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工单对话消息（service_ticket_message）
 */
@Data
@TableName("service_ticket_message")
public class ServiceTicketMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ticketId;

    private Long senderId;

    /** 1-用户 2-客服 3-系统 */
    private Integer senderType;

    private String content;

    private LocalDateTime createTime;
}
