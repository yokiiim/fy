package com.fy.ai.context;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.IdUtil;
import com.fy.ai.constants.Constant;
import com.fy.config.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ai.chat.model.ToolContext;

import java.util.Map;

/**
 * 一次对话请求的身份上下文
 *
 * 设计要点：
 * 1. 身份只由 JWT 解析后显式传入，不再依赖 ThreadLocal（流式响应会切线程）
 * 2. 工具执行时由 Spring AI 通过 ToolContext 注入，保证取到的是真实登录用户
 * 3. requestId 用于串联 user 消息、assistant 消息、trace、工具调用记录
 */
public record ChatContext(Long userId, Integer role, String sessionId, String requestId) {

    /**
     * 从 HTTP 请求构建：身份来自 AuthInterceptor 解析 JWT 后写入的 request attribute
     * 未登录按游客处理（userId=0，role=null），游客无法调用需要角色的工具
     */
    public static ChatContext of(HttpServletRequest request, String sessionId) {
        Long userId = (Long) request.getAttribute(AuthInterceptor.ATTR_USER_ID);
        Integer role = (Integer) request.getAttribute(AuthInterceptor.ATTR_USER_ROLE);
        return new ChatContext(
                userId == null ? 0L : userId,
                role,
                sessionId == null || sessionId.isBlank() ? IdUtil.fastSimpleUUID() : sessionId,
                IdUtil.fastSimpleUUID());
    }

    /**
     * 从 Spring AI 的 ToolContext 还原（工具执行线程里使用）
     */
    public static ChatContext from(ToolContext toolContext) {
        Map<String, Object> map = toolContext == null ? Map.of() : toolContext.getContext();
        return new ChatContext(
                Convert.toLong(map.get(Constant.USER_ID), 0L),
                Convert.toInt(map.get(Constant.ROLE)),
                Convert.toStr(map.get(Constant.SESSION_ID)),
                Convert.toStr(map.get(Constant.REQUEST_ID)));
    }

    public long safeUserId() {
        return userId == null ? 0L : userId;
    }

    /**
     * 对话 ID：用户 id + 会话 id，保证不同用户会话隔离
     */
    public String conversationId() {
        return this.safeUserId() + "_" + sessionId;
    }

    /**
     * 是否已登录（游客 userId=0 不算）
     */
    public boolean isLogin() {
        return userId != null && userId > 0;
    }

    public ChatContext withRequestId(String newRequestId) {
        return new ChatContext(userId, role, sessionId, newRequestId);
    }
}
