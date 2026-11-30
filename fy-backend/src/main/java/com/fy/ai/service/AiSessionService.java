package com.fy.ai.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fy.ai.context.ChatContext;
import com.fy.ai.entity.AiChatMessage;
import com.fy.ai.entity.AiChatSession;
import com.fy.ai.mapper.AiChatMessageMapper;
import com.fy.ai.mapper.AiChatSessionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 会话落库：
 * 1. 会话元信息（ai_chat_session）按 (user_id, session_id) 唯一
 * 2. 消息冷存（ai_chat_message），Redis ChatMemory 仍是热数据
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSessionService {

    private static final int TITLE_MAX_LENGTH = 50;

    private final AiChatSessionMapper sessionMapper;
    private final AiChatMessageMapper messageMapper;

    /**
     * 当前用户的会话列表：按最近活跃时间倒序
     */
    public List<AiChatSession> listSessions(Long userId) {
        return sessionMapper.selectList(new LambdaQueryWrapper<AiChatSession>()
                .eq(AiChatSession::getUserId, userId)
                .orderByDesc(AiChatSession::getLastTime)
                .last("LIMIT 50"));
    }

    /**
     * 会话消息回放：先校验会话归属，再按时间正序返回
     */
    public List<AiChatMessage> listMessages(Long userId, String sessionId) {
        if (StrUtil.isBlank(sessionId)) {
            return List.of();
        }
        AiChatSession session = this.select(userId, sessionId);
        if (session == null) {
            return List.of();
        }
        return messageMapper.selectList(new LambdaQueryWrapper<AiChatMessage>()
                .eq(AiChatMessage::getChatSessionId, session.getId())
                .orderByAsc(AiChatMessage::getId)
                .last("LIMIT 200"));
    }

    /**
     * 按 (userId, sessionId) 获取或创建会话
     */
    public AiChatSession ensure(ChatContext context) {
        Long userId = context.safeUserId();
        AiChatSession session = this.select(userId, context.sessionId());
        if (session != null) {
            return session;
        }

        session = new AiChatSession();
        session.setUserId(userId);
        session.setSessionId(context.sessionId());
        session.setMessageCount(0);
        session.setLastTime(LocalDateTime.now());
        try {
            sessionMapper.insert(session);
            return session;
        } catch (DuplicateKeyException e) {
            // 并发首次创建，唯一索引兜底后回查
            AiChatSession existing = this.select(userId, context.sessionId());
            if (existing == null) {
                throw e;
            }
            return existing;
        }
    }

    /**
     * 记录用户问题：首次提问时生成会话标题
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordUserQuestion(ChatContext context, String question) {
        AiChatSession session = this.ensure(context);
        if (StrUtil.isBlank(session.getTitle())) {
            sessionMapper.update(null, new LambdaUpdateWrapper<AiChatSession>()
                    .eq(AiChatSession::getId, session.getId())
                    .set(AiChatSession::getTitle, StrUtil.maxLength(question, TITLE_MAX_LENGTH)));
        }
        this.appendMessage(session, context, "user", question);
    }

    /**
     * 记录助手回答
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordAssistantAnswer(ChatContext context, String agentType, String model, String answer) {
        if (StrUtil.isBlank(answer)) {
            return;
        }
        AiChatSession session = this.ensure(context);
        this.appendMessage(session, context, "assistant", answer);
        this.bindAgent(session.getId(), agentType, model);
    }

    /**
     * 更新会话最近命中的智能体与模型
     */
    public void bindAgent(ChatContext context, String agentType, String model) {
        AiChatSession session = this.ensure(context);
        this.bindAgent(session.getId(), agentType, model);
    }

    private void bindAgent(Long sessionId, String agentType, String model) {
        if (StrUtil.isBlank(agentType) && StrUtil.isBlank(model)) {
            return;
        }
        sessionMapper.update(null, new LambdaUpdateWrapper<AiChatSession>()
                .eq(AiChatSession::getId, sessionId)
                .set(StrUtil.isNotBlank(agentType), AiChatSession::getAgentType, agentType)
                .set(StrUtil.isNotBlank(model), AiChatSession::getModel, model));
    }

    private void appendMessage(AiChatSession session, ChatContext context, String role, String content) {
        AiChatMessage message = new AiChatMessage();
        message.setChatSessionId(session.getId());
        message.setUserId(context.safeUserId());
        message.setRole(role);
        message.setContent(content);
        message.setRequestId(context.requestId());
        messageMapper.insert(message);

        sessionMapper.update(null, new LambdaUpdateWrapper<AiChatSession>()
                .eq(AiChatSession::getId, session.getId())
                .setSql("message_count = message_count + 1")
                .set(AiChatSession::getLastTime, LocalDateTime.now()));
    }

    private AiChatSession select(Long userId, String sessionId) {
        return sessionMapper.selectOne(new LambdaQueryWrapper<AiChatSession>()
                .eq(AiChatSession::getUserId, userId)
                .eq(AiChatSession::getSessionId, sessionId));
    }
}
