package com.fy.ai.service;

import com.fy.ai.context.ChatContext;
import com.fy.ai.vo.ChatEventVO;
import reactor.core.publisher.Flux;

public interface ChatService {

    /**
     * 流式聊天（SSE），身份与请求 id 由 ChatContext 显式传入
     */
    Flux<ChatEventVO> chat(String question, ChatContext context);

    /**
     * 停止生成：按用户维度隔离，避免中断他人会话
     */
    void stop(String sessionId, Long userId);

    /**
     * 普通聊天（占位，后续同步接口用）
     */
    String chatText(String question);
}
