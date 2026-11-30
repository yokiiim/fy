package com.fy.ai.tool;

import cn.hutool.core.util.StrUtil;
import com.fy.ai.annotation.AgentTool;
import com.fy.ai.config.AIProperties;
import com.fy.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.support.AopUtils;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 工具注册器：把普通 @Tool 方法包装成受治理的 ToolCallback
 *
 * 未标注 @AgentTool 的工具不托管（保持 Spring AI 原生行为），
 * 但建议所有会被模型调用的工具都标注，避免出现无权限、无审计的裸工具。
 */
@Component
@RequiredArgsConstructor
public class AgentToolRegistrar {

    private final ToolExecutionGuard guard;
    private final AIProperties aiProperties;

    /** 工具名 → 策略 + 原始回调，供「用户确认后按名执行」复用同一套守卫 */
    private final Map<String, RegisteredTool> registry = new ConcurrentHashMap<>();

    /** 同一个工具 Bean 只包装一次，多个 Agent 共享同一批回调，避免重复注册互相覆盖 */
    private final Map<Object, ToolCallback[]> callbackCache = new ConcurrentHashMap<>();

    public ToolCallback[] register(Object toolBean) {
        return this.callbackCache.computeIfAbsent(toolBean, this::doRegister);
    }

    private ToolCallback[] doRegister(Object toolBean) {
        Map<String, AgentTool> annotations = this.scanAnnotations(toolBean);
        ToolCallback[] rawCallbacks = MethodToolCallbackProvider.builder()
                .toolObjects(toolBean)
                .build()
                .getToolCallbacks();

        ToolCallback[] callbacks = new ToolCallback[rawCallbacks.length];
        for (int i = 0; i < rawCallbacks.length; i++) {
            ToolCallback raw = rawCallbacks[i];
            String toolName = raw.getToolDefinition().name();
            AgentTool annotation = annotations.get(toolName);
            if (annotation == null) {
                callbacks[i] = raw;
                continue;
            }
            ToolPolicy policy = this.toPolicy(toolName, annotation);
            this.registry.put(toolName, new RegisteredTool(policy, raw));
            callbacks[i] = new GuardedToolCallback(raw, policy, guard);
        }
        return callbacks;
    }

    /**
     * 已确认的写操作：按工具名执行，ToolContext 带上 confirmed 标记跳过确认分支，
     * 幂等键仍由 userId + sessionId + 工具名 + 入参哈希生成，因此重复确认不会重复执行。
     */
    public String executeConfirmed(String toolName, String toolInput, Map<String, Object> context) {
        RegisteredTool tool = this.registry.get(toolName);
        if (tool == null) {
            throw new BizException(400, "未知工具：" + toolName);
        }
        return this.guard.execute(tool.policy(), tool.delegate(), toolInput, new ToolContext(context));
    }

    public record RegisteredTool(ToolPolicy policy, ToolCallback delegate) {
    }

    private Map<String, AgentTool> scanAnnotations(Object toolBean) {
        Map<String, AgentTool> map = new HashMap<>();
        // Bean 被 AOP 代理时，代理类的方法上没有注解，必须取原始类型
        Class<?> targetClass = AopUtils.getTargetClass(toolBean);
        for (Method method : targetClass.getMethods()) {
            AgentTool annotation = method.getAnnotation(AgentTool.class);
            if (annotation == null) {
                continue;
            }
            String name = StrUtil.isBlank(annotation.name()) ? method.getName() : annotation.name();
            map.put(name, annotation);
        }
        return map;
    }

    private ToolPolicy toPolicy(String toolName, AgentTool annotation) {
        // 写工具漏标确认/幂等会直接变成「裸工具」，在启动注册阶段就 fail-fast
        if (!annotation.readOnly()) {
            if (!annotation.requireConfirm()) {
                throw new IllegalStateException("写工具必须开启二次确认: " + toolName);
            }
            if (!annotation.idempotent()) {
                throw new IllegalStateException("写工具必须声明幂等: " + toolName);
            }
        }
        return new ToolPolicy(
                toolName,
                annotation.readOnly(),
                annotation.idempotent(),
                annotation.idemScope(),
                annotation.requireConfirm(),
                annotation.confirmText(),
                annotation.requiredRoles(),
                annotation.timeoutMs(),
                annotation.maxResultChars(),
                annotation.audit());
    }
}
