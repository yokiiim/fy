package com.fy.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工单操作流水（service_ticket_log）
 */
@Data
@TableName("service_ticket_log")
public class ServiceTicketLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ticketId;

    private Long operatorId;

    /** CREATE / CLAIM / TRANSFER / REPLY / RESOLVE / CLOSE */
    private String action;

    private String detail;

    private LocalDateTime createTime;
}
