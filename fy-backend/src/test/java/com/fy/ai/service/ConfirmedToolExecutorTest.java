package com.fy.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.config.AIProperties;
import com.fy.ai.context.ChatContext;
import com.fy.ai.tool.AgentToolRegistrar;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 确认执行入口测试：首次执行、结果回放、结果写回会话
 */
class ConfirmedToolExecutorTest {

    private FakeConfirmService confirmService;
    private FakeRegistrar registrar;
    private FakeSessionService sessionService;
    private ConfirmedToolExecutor executor;

    @BeforeEach
    void setUp() {
        this.confirmService = new FakeConfirmService();
        this.registrar = new FakeRegistrar();
        this.sessionService = new FakeSessionService();
        this.executor = new ConfirmedToolExecutor(this.registrar, this.confirmService,
                this.sessionService, new ObjectMapper());
    }

    @Test
    @DisplayName("首次确认执行工具并缓存结果")
    void 首次确认执行() {
        this.confirmService.pending = new AiConfirmService.PendingConfirm(
                8L, "s-1", "createCourseOrder", "{\"courseId\":2}", "确认购买？", 0L);

        Map<String, Object> result = this.executor.confirm("token-1", new ChatContext(8L, 2, null, "r-1"));

        assertThat(this.registrar.calls).isEqualTo(1);
        assertThat(result).containsKey("toolName");
        assertThat(result.get("toolName")).isEqualTo("createCourseOrder");
        assertThat(this.confirmService.cachedWrite).isEqualTo(result);
        assertThat(this.sessionService.recorded).contains("9");
    }

    @Test
    @DisplayName("同一令牌重试直接回放，不重复执行工具")
    void 重复确认回放() {
        this.confirmService.cached = Map.of("toolName", "createCourseOrder",
                "result", Map.of("orderId", "9"));

        Map<String, Object> result = this.executor.confirm("token-1", new ChatContext(8L, 2, null, "r-1"));

        assertThat(this.registrar.calls).isZero();
        assertThat(result).isEqualTo(this.confirmService.cached);
        assertThat(this.sessionService.recorded).isNull();
    }

    private static class FakeConfirmService extends AiConfirmService {

        private Map<String, Object> cached;
        private PendingConfirm pending;
        private Map<String, Object> cachedWrite;

        private FakeConfirmService() {
            super(null, new ObjectMapper());
        }

        @Override
        public Map<String, Object> cachedResult(String token, Long userId) {
            return this.cached;
        }

        @Override
        public PendingConfirm consume(String token, Long userId) {
            return this.pending;
        }

        @Override
        public void cacheResult(String token, Long userId, Map<String, Object> data) {
            this.cachedWrite = data;
        }
    }

    private static class FakeRegistrar extends AgentToolRegistrar {

        private int calls;

        private FakeRegistrar() {
            super(null, new AIProperties());
        }

        @Override
        public String executeConfirmed(String toolName, String toolInput, Map<String, Object> context) {
            this.calls++;
            return "{\"success\":true,\"orderId\":\"9\"}";
        }
    }

    private static class FakeSessionService extends AiSessionService {

        private String recorded;

        private FakeSessionService() {
            super(null, null);
        }

        @Override
        public void recordAssistantAnswer(ChatContext context, String agentType, String model, String answer) {
            this.recorded = answer;
        }
    }
}
