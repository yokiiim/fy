package com.fy.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内消息行为事件（message_event）
 */
@Data
@TableName("message_event")
public class MessageEvent {

    public static final String EXPOSE = "EXPOSE";
    public static final String READ = "READ";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long messageId;

    private Long userId;

    /** EXPOSE-列表曝光 READ-已读 */
    private String eventType;

    private LocalDateTime createTime;
}
