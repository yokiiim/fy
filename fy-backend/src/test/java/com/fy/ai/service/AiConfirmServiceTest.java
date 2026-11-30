package com.fy.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.context.ChatContext;
import com.fy.common.exception.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 写操作确认令牌测试：一次有效、归属校验、结果回放
 */
class AiConfirmServiceTest {

    private ValueOperations<String, String> ops;
    private AiConfirmService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        this.ops = mock(ValueOperations.class);
        StringRedisTemplate template = new StringRedisTemplate() {
            @Override
            public ValueOperations<String, String> opsForValue() {
                return ops;
            }
        };
        this.service = new AiConfirmService(template, new ObjectMapper());
    }

    @Test
    @DisplayName("他人令牌不能确认")
    void 他人令牌被拒绝() {
        String json = this.createAndCapture();
        when(this.ops.getAndDelete(anyString())).thenReturn(json);

        assertThatThrownBy(() -> this.service.consume("token-1", 7L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权确认");
    }

    @Test
    @DisplayName("令牌只能消费一次")
    void 重复消费返回409() {
        when(this.ops.getAndDelete(anyString())).thenReturn(null);

        assertThatThrownBy(() -> this.service.consume("token-1", 8L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("确认已失效");
    }

    @Test
    @DisplayName("已执行结果按令牌回放，且校验归属")
    void 结果回放() {
        this.service.cacheResult("token-2", 8L, Map.of("orderId", "9"));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
        verify(this.ops).set(key.capture(), value.capture(), any(Duration.class));
        when(this.ops.get(key.getValue())).thenReturn(value.getValue());

        assertThat(this.service.cachedResult("token-2", 8L)).containsEntry("orderId", "9");
        assertThatThrownBy(() -> this.service.cachedResult("token-2", 7L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权确认");
    }

    @Test
    @DisplayName("没有缓存结果时返回 null，继续走一次性令牌逻辑")
    void 无缓存返回null() {
        when(this.ops.get(anyString())).thenReturn(null);

        assertThat(this.service.cachedResult("token-3", 8L)).isNull();
    }

    private String createAndCapture() {
        this.service.create(new ChatContext(8L, 2, "s-1", "r-1"), "createCourseOrder",
                "{\"courseId\":2}", "确认购买？");
        ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
        verify(this.ops).set(anyString(), value.capture(), any(Duration.class));
        return value.getValue();
    }
}
