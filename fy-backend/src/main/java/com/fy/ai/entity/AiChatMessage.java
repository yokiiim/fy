package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 对话消息冷存（对应 ai_chat_message）
 * 热数据仍在 Redis ChatMemory，落库用于回放、审计与跨实例排查
 */
@Data
@TableName("ai_chat_message")
public class AiChatMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** ai_chat_session.id */
    private Long chatSessionId;

    private Long userId;

    /** user / assistant */
    private String role;

    private String content;

    /** 同一次请求的 user 与 assistant 消息共用 */
    private String requestId;

    private LocalDateTime createTime;
}
