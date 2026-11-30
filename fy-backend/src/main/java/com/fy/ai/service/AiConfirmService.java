package com.fy.ai.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.context.ChatContext;
import com.fy.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

/**
 * 写操作确认令牌
 *
 * 只存「由谁、在哪个会话、准备调用哪个工具、入参是什么」，
 * 令牌一次有效（确认时 GETDEL），业务参数不经过前端，避免确认内容被篡改。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiConfirmService {

    /** 令牌有效期：5 分钟足够用户阅读确认卡片 */
    public static final long TTL_SECONDS = 300L;

    private static final String KEY_PREFIX = "fy:ai:confirm:";
    /** 已执行结果短缓存：确认响应丢失时，重复确认回放同一结果而不是 409 */
    private static final String RESULT_PREFIX = "fy:ai:confirm:result:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public String create(ChatContext context, String toolName, String toolInput, String confirmText) {
        String token = IdUtil.fastSimpleUUID();
        PendingConfirm pending = new PendingConfirm(
                context.safeUserId(),
                context.sessionId(),
                toolName,
                toolInput,
                confirmText,
                System.currentTimeMillis() + TTL_SECONDS * 1000);
        try {
            this.redisTemplate.opsForValue().set(KEY_PREFIX + token,
                    this.objectMapper.writeValueAsString(pending), Duration.ofSeconds(TTL_SECONDS));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("确认令牌生成失败", e);
        }
        log.info("[ai-confirm] 生成令牌 tool={}, userId={}, sessionId={}",
                toolName, context.safeUserId(), context.sessionId());
        return token;
    }

    /**
     * 消费令牌：GETDEL 保证一次有效，过期或已使用都返回 409
     */
    public PendingConfirm consume(String token, Long userId) {
        if (StrUtil.isBlank(token)) {
            throw new BizException(400, "确认令牌不能为空");
        }
        String value = this.redisTemplate.opsForValue().getAndDelete(KEY_PREFIX + token);
        if (value == null) {
            throw new BizException(409, "确认已失效或已处理，请重新发起");
        }
        PendingConfirm pending;
        try {
            pending = this.objectMapper.readValue(value, PendingConfirm.class);
        } catch (JsonProcessingException e) {
            throw new BizException(409, "确认信息已损坏，请重新发起");
        }
        if (userId == null || !userId.equals(pending.userId())) {
            throw new BizException(403, "无权确认该操作");
        }
        log.info("[ai-confirm] 消费令牌 tool={}, userId={}", pending.toolName(), userId);
        return pending;
    }

    /**
     * 已执行结果：同一令牌重试时直接回放，避免「订单已创建但用户看到 409」
     */
    public Map<String, Object> cachedResult(String token, Long userId) {
        if (StrUtil.isBlank(token)) {
            return null;
        }
        String value = this.redisTemplate.opsForValue().get(RESULT_PREFIX + token);
        if (value == null) {
            return null;
        }
        ConfirmedResult result;
        try {
            result = this.objectMapper.readValue(value, ConfirmedResult.class);
        } catch (JsonProcessingException e) {
            return null;
        }
        if (userId == null || !userId.equals(result.userId())) {
            throw new BizException(403, "无权确认该操作");
        }
        return result.data();
    }

    public void cacheResult(String token, Long userId, Map<String, Object> data) {
        if (StrUtil.isBlank(token) || userId == null || data == null) {
            return;
        }
        try {
            this.redisTemplate.opsForValue().set(RESULT_PREFIX + token,
                    this.objectMapper.writeValueAsString(new ConfirmedResult(userId, data)),
                    Duration.ofSeconds(TTL_SECONDS));
        } catch (JsonProcessingException e) {
            log.warn("[ai-confirm] 结果缓存失败 token={}, error={}", token, e.getMessage());
        }
    }

    public record PendingConfirm(Long userId,
                                 String sessionId,
                                 String toolName,
                                 String toolInput,
                                 String confirmText,
                                 long expireAt) {
    }

    public record ConfirmedResult(Long userId, Map<String, Object> data) {
    }
}
