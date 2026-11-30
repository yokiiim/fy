package com.fy.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 提醒触达日报（message_reach_daily）
 */
@Data
@TableName("message_reach_daily")
public class MessageReachDaily {

    @TableId(type = IdType.INPUT)
    private LocalDate statDate;

    private Integer sent;

    private Integer exposed;

    private Integer readCnt;

    private Integer converted;

    private LocalDateTime updateTime;
}
