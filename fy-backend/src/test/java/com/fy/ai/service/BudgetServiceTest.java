package com.fy.ai.service;

import com.fy.ai.config.AIProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Token 预算：预检、记账、游客与 Redis 异常降级
 */
class BudgetServiceTest {

    private ValueOperations<String, String> ops;
    private AIProperties properties;
    private BudgetService service;
    private String expiredKey;
    private Duration expiredTtl;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        this.ops = mock(ValueOperations.class);
        StringRedisTemplate template = new StringRedisTemplate() {
            @Override
            public ValueOperations<String, String> opsForValue() {
                return ops;
            }

            @Override
            public Boolean expire(String key, Duration timeout) {
                expiredKey = key;
                expiredTtl = timeout;
                return true;
            }
        };
        this.properties = new AIProperties();
        this.service = new BudgetService(template, this.properties);
    }

    @Test
    @DisplayName("未超预算放行，达到预算拒绝")
    void 预算边界() {
        this.properties.getBudget().setDailyTokensPerUser(100);
        when(this.ops.get(anyString())).thenReturn("99", "100");

        assertThat(this.service.allowed(3L)).isTrue();
        assertThat(this.service.allowed(3L)).isFalse();
    }

    @Test
    @DisplayName("关闭预算不读 Redis，直接放行")
    void 关闭预算() {
        this.properties.getBudget().setEnabled(false);

        assertThat(this.service.allowed(3L)).isTrue();
        verifyNoInteractions(this.ops);
    }

    @Test
    @DisplayName("游客不参与预算")
    void 游客放行() {
        this.properties.getBudget().setDailyTokensPerUser(1);

        assertThat(this.service.allowed(0L)).isTrue();
        verifyNoInteractions(this.ops);
    }

    @Test
    @DisplayName("记账按 prompt + completion 累加并设置过期")
    void 记账累加() {
        this.service.consume(3L, 120, 80);

        verify(this.ops).increment(anyString(), eq(200L));
        // 过期时间用于跨天自动清理
        assertThat(this.expiredTtl).isEqualTo(Duration.ofDays(2));
        assertThat(this.expiredKey).contains("3");
    }

    @Test
    @DisplayName("Redis 异常时放行，不影响主链路")
    void Redis异常放行() {
        this.properties.getBudget().setDailyTokensPerUser(100);
        when(this.ops.get(anyString())).thenThrow(new RuntimeException("redis down"));

        assertThat(this.service.allowed(3L)).isTrue();
    }

    @Test
    @DisplayName("查询用量：无记录返回 0")
    void 查询用量() {
        when(this.ops.get(anyString())).thenReturn(null);

        assertThat(this.service.used(3L)).isZero();
    }
}
