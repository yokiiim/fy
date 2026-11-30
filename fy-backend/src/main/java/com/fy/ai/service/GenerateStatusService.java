package com.fy.ai.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.BoundHashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 生成状态管理：标记某个用户某个会话是否正在生成
 *
 * key 带 userId，保证 A 用户无法中断 B 用户的会话
 */
@Service
@RequiredArgsConstructor
public class GenerateStatusService {

    private static final String KEY_PREFIX = "AI:GENERATE_STATUS:";

    private final StringRedisTemplate stringRedisTemplate;

    public void start(Long userId, String sessionId) {
        this.ops(userId).put(sessionId, "true");
    }

    public void stop(Long userId, String sessionId) {
        this.ops(userId).delete(sessionId);
    }

    public boolean isActive(Long userId, String sessionId) {
        return this.ops(userId).get(sessionId) != null;
    }

    private BoundHashOperations<String, String, String> ops(Long userId) {
        return this.stringRedisTemplate.boundHashOps(KEY_PREFIX + (userId == null ? 0L : userId));
    }
}
