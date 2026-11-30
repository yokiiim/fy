package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 会话元信息（对应 ai_chat_session）
 * 只存会话级信息，逐条消息冷存在 ai_chat_message
 */
@Data
@TableName("ai_chat_session")
public class AiChatSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 客户端会话 ID */
    private String sessionId;

    /** 用户 ID，0 表示游客 */
    private Long userId;

    /** 会话标题（首问截断） */
    private String title;

    /** 最近一次命中的智能体 */
    private String agentType;

    /** 模型提供方：dashscope / openai */
    private String model;

    /** 消息条数 */
    private Integer messageCount;

    /** 最后消息时间 */
    private LocalDateTime lastTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
