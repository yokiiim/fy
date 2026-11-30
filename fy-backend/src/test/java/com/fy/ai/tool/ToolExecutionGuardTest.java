package com.fy.ai.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.config.AIProperties;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.entity.AiToolCall;
import com.fy.ai.enums.IdemScope;
import com.fy.ai.service.AiToolCallService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 工具执行守卫测试：角色校验、幂等回放、审计、超时、入参规范化
 *
 * 不用 Mockito：AiToolCallService 是具体类，JDK 24 下无法内联 mock，
 * 这里用手写子类覆盖持久化方法。
 */
class ToolExecutionGuardTest {

    private FakeToolCallService store;
    private ToolExecutionGuard guard;

    @BeforeEach
    void setUp() {
        this.store = new FakeToolCallService();
        this.guard = new ToolExecutionGuard(this.store, null, new AIProperties(), new ObjectMapper());
    }

    @Test
    @DisplayName("角色不匹配时直接拦截，不产生幂等记录")
    void 越权调用被拦截() {
        ToolPolicy policy = this.policy(2, false, true, 0);

        String result = this.guard.execute(policy, this.delegate(input -> "{}", false),
                "{\"courseId\":2}", this.context(1));

        assertThat(result).contains("无权调用");
        assertThat(this.store.startedKeys).isEmpty();
    }

    @Test
    @DisplayName("幂等命中 SUCCESS 时直接回放首次结果，不再执行工具")
    void 幂等命中直接回放() {
        AiToolCall existing = new AiToolCall();
        existing.setStatus("SUCCESS");
        existing.setResultJson("{\"orderId\":\"9\"}");
        this.store.existing = existing;
        AtomicBoolean called = new AtomicBoolean(false);
        ToolPolicy policy = this.policy(2, false, true, 0);

        String result = this.guard.execute(policy, this.delegate(input -> {
            called.set(true);
            return "{}";
        }, false), "{\"courseId\":2}", this.context(2));

        assertThat(result).isEqualTo("{\"orderId\":\"9\"}");
        assertThat(called).isFalse();
    }

    @Test
    @DisplayName("首次执行成功后写入审计结果")
    void 首次执行写审计() {
        ToolPolicy policy = this.policy(2, false, true, 0);

        String result = this.guard.execute(policy, this.delegate(input -> "{\"success\":true}", false),
                "{\"courseId\":2}", this.context(2));

        assertThat(result).isEqualTo("{\"success\":true}");
        assertThat(this.store.successResult).isEqualTo("{\"success\":true}");
        assertThat(this.store.startedKeys).hasSize(1);
    }

    @Test
    @DisplayName("工具执行超时返回错误并标记失败")
    void 工具超时() {
        ToolPolicy policy = this.policy(2, false, true, 50);

        String result = this.guard.execute(policy, this.delegate(input -> "{}", true),
                "{}", this.context(2));

        assertThat(result).contains("执行超时");
        assertThat(this.store.errorMsg).contains("执行超时");
    }

    @Test
    @DisplayName("参数键顺序不同也生成同一个幂等键")
    void 参数规范化() {
        ToolPolicy policy = this.policy(2, false, true, 0);
        ToolCallback delegate = this.delegate(input -> "{\"success\":true}", false);

        this.guard.execute(policy, delegate, "{\"courseId\":2,\"days\":7}", this.context(2));
        this.guard.execute(policy, delegate, "{\"days\":7,\"courseId\":2}", this.context(2));

        assertThat(this.store.startedKeys).hasSize(2);
        assertThat(this.store.startedKeys.get(0)).isEqualTo(this.store.startedKeys.get(1));
    }

    private ToolPolicy policy(int role, boolean confirm, boolean idempotent, long timeoutMs) {
        return new ToolPolicy("createCourseOrder", false, idempotent, IdemScope.SESSION,
                confirm, "", new int[]{role}, timeoutMs, 4000, true);
    }

    private ToolContext context(Integer role) {
        return new ToolContext(Map.of(
                Constant.USER_ID, 7L,
                Constant.ROLE, role,
                Constant.SESSION_ID, "s-1",
                Constant.REQUEST_ID, "r-1"));
    }

    private ToolCallback delegate(Function<String, String> function, boolean slow) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return null;
            }

            @Override
            public String call(String toolInput) {
                return this.call(toolInput, new ToolContext(Map.of()));
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                if (slow) {
                    try {
                        Thread.sleep(300);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return function.apply(toolInput);
            }
        };
    }

    private static class FakeToolCallService extends AiToolCallService {

        private AiToolCall existing;
        private final List<String> startedKeys = new ArrayList<>();
        private String successResult;
        private String errorMsg;

        private FakeToolCallService() {
            super(null);
        }

        @Override
        public AiToolCall find(String idemKey) {
            return this.existing;
        }

        @Override
        public Long start(ChatContext context, String toolName, String argsHash, String idemKey) {
            this.startedKeys.add(idemKey);
            return 1L;
        }

        @Override
        public Long reclaim(Long id, ChatContext context) {
            return id;
        }

        @Override
        public void success(Long id, String resultJson, int costMs) {
            this.successResult = resultJson;
        }

        @Override
        public void failed(Long id, String errorMsg, int costMs) {
            this.errorMsg = errorMsg;
        }

        @Override
        public int reconcilePending(LocalDateTime deadline) {
            return 0;
        }
    }
}
