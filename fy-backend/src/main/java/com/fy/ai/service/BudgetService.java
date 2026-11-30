package com.fy.ai.service;

import com.fy.ai.config.AIProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;

/**
 * Token 用量治理
 *
 * 1. 单用户按天累计 prompt + completion tokens，存 Redis，key 带日期，次日自然重置
 * 2. 调用模型前先预检，超预算直接返回固定话术，不再产生模型费用
 * 3. Redis 异常时放行：治理组件不能成为主链路的单点故障
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BudgetService {

    private static final String KEY_PREFIX = "fy:ai:budget:";

    private final StringRedisTemplate redisTemplate;
    private final AIProperties aiProperties;

    /**
     * 预检：是否还有预算；未开启、游客、异常时一律放行
     */
    public boolean allowed(Long userId) {
        AIProperties.Budget config = this.aiProperties.getBudget();
        if (!config.isEnabled() || config.getDailyTokensPerUser() <= 0
                || userId == null || userId <= 0) {
            return true;
        }
        try {
            String value = this.redisTemplate.opsForValue().get(this.key(userId));
            int used = value == null ? 0 : Integer.parseInt(value);
            return used < config.getDailyTokensPerUser();
        } catch (Exception e) {
            log.warn("[budget] 读取失败，按放行处理 userId={}, error={}", userId, e.getMessage());
            return true;
        }
    }

    /**
     * 记账：模型调用结束后累计实际 token；失败只打日志
     */
    public void consume(Long userId, Integer promptTokens, Integer completionTokens) {
        AIProperties.Budget config = this.aiProperties.getBudget();
        if (!config.isEnabled() || config.getDailyTokensPerUser() <= 0
                || userId == null || userId <= 0) {
            return;
        }
        int delta = (promptTokens == null ? 0 : promptTokens)
                + (completionTokens == null ? 0 : completionTokens);
        if (delta <= 0) {
            return;
        }
        try {
            String key = this.key(userId);
            this.redisTemplate.opsForValue().increment(key, delta);
            // 多保留一天，便于排查跨天边界问题
            this.redisTemplate.expire(key, Duration.ofDays(2));
        } catch (Exception e) {
            log.warn("[budget] 记账失败 userId={}, tokens={}, error={}", userId, delta, e.getMessage());
        }
    }

    /**
     * 当前用户今日已用量，供观测与排查
     */
    public int used(Long userId) {
        if (userId == null || userId <= 0) {
            return 0;
        }
        try {
            String value = this.redisTemplate.opsForValue().get(this.key(userId));
            return value == null ? 0 : Integer.parseInt(value);
        } catch (Exception e) {
            log.warn("[budget] 查询用量失败 userId={}, error={}", userId, e.getMessage());
            return 0;
        }
    }

    String key(Long userId) {
        return KEY_PREFIX + userId + ":" + LocalDate.now();
    }
}
