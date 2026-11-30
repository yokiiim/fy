package com.fy.ai.tool;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.config.AIProperties;
import com.fy.ai.config.ToolResultHolder;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.entity.AiToolCall;
import com.fy.ai.enums.IdemScope;
import com.fy.ai.service.AiConfirmService;
import com.fy.ai.service.AiToolCallService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 工具执行守卫（harness 的「工具层」）
 *
 * 固定顺序：身份 → 角色 → 幂等 → 超时 → 审计 → 结果裁剪
 * 工具内部抛错不向上抛，统一转成 error 结构回给模型，让模型自己决定怎么向用户解释
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ToolExecutionGuard {

    /**
     * 工具执行线程池：隔离模型调用线程与业务方法，超时可中断
     *
     * 使用有界队列而不是 cachedThreadPool：工具调用是外部依赖，必须限流，
     * 排队满时快速失败，避免把整个进程的线程打满。
     */
    private static final ThreadPoolExecutor TOOL_POOL = new ThreadPoolExecutor(
            4, 16, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(200),
            r -> {
                Thread thread = new Thread(r, "agent-tool");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    private final AiToolCallService toolCallService;
    private final AiConfirmService confirmService;
    private final AIProperties aiProperties;
    private final ObjectMapper objectMapper;

    public String execute(ToolPolicy policy, ToolCallback delegate, String toolInput, ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);

        // 1. 角色校验
        if (!policy.allows(context.role())) {
            log.warn("[agent-tool] 越权调用被拦截, tool={}, userId={}, role={}",
                    policy.name(), context.safeUserId(), context.role());
            return this.error("当前用户无权调用该工具");
        }

        // 2. 二次确认：未确认时只生成令牌，不产生任何副作用
        if (policy.requireConfirm() && !this.isConfirmed(toolContext)) {
            return this.pendingConfirm(policy, context, toolInput);
        }

        String argsHash = SecureUtil.sha256(this.canonicalArgs(toolInput));
        String idemKey = this.buildIdemKey(policy, context, argsHash);

        // 3. 幂等：SUCCESS 回放首次结果；FAILED 允许重试；PENDING 视为处理中
        long start = System.currentTimeMillis();
        Long rowId = null;
        if (policy.audit() || policy.idempotent()) {
            AiToolCall existing = policy.idempotent() ? toolCallService.find(idemKey) : null;
            if (existing != null) {
                if ("SUCCESS".equals(existing.getStatus())) {
                    log.info("[agent-tool] 幂等命中, tool={}, idemKey={}", policy.name(), idemKey);
                    return existing.getResultJson();
                }
                if (!"FAILED".equals(existing.getStatus())) {
                    return this.error("相同的操作正在处理中，请稍后再试");
                }
                // 业务校验失败后用户补齐条件再试，不能把同一个幂等键永久锁死
                rowId = toolCallService.reclaim(existing.getId(), context);
                if (rowId == null) {
                    return this.error("相同的操作正在处理中，请稍后再试");
                }
                log.info("[agent-tool] 重试失败记录, tool={}, rowId={}", policy.name(), rowId);
            } else {
                try {
                    rowId = toolCallService.start(context, policy.name(), argsHash, idemKey);
                } catch (DuplicateKeyException e) {
                    // 并发重复调用，唯一索引兜底
                    AiToolCall concurrent = toolCallService.find(idemKey);
                    if (concurrent != null && "SUCCESS".equals(concurrent.getStatus())) {
                        return concurrent.getResultJson();
                    }
                    return this.error("相同的操作正在处理中，请稍后再试");
                }
            }
        }

        try {
            String raw = this.invoke(policy, delegate, toolInput, toolContext);
            int costMs = (int) (System.currentTimeMillis() - start);
            toolCallService.success(rowId, raw, costMs);
            return this.truncate(raw, policy.maxResultChars());
        } catch (Exception e) {
            int costMs = (int) (System.currentTimeMillis() - start);
            log.warn("[agent-tool] 执行失败, tool={}, cost={}ms, error={}", policy.name(), costMs, e.getMessage());
            toolCallService.failed(rowId, e.getMessage(), costMs);
            return this.error("工具执行失败：" + e.getMessage());
        }
    }

    /**
     * 二次确认：生成一次性令牌并写入工具结果保持器，由 AbstractAgent 转成 1005 事件推给前端
     */
    private String pendingConfirm(ToolPolicy policy, ChatContext context, String toolInput) {
        String confirmText = StrUtil.blankToDefault(policy.confirmText(), "确认执行该操作？");
        String token = this.confirmService.create(context, policy.name(), toolInput, confirmText);

        Map<String, Object> payload = new HashMap<>();
        payload.put("confirmToken", token);
        payload.put("toolName", policy.name());
        payload.put("confirmText", confirmText);
        payload.put("args", toolInput);
        payload.put("expireSeconds", AiConfirmService.TTL_SECONDS);
        ToolResultHolder.put(context.requestId(), Constant.CONFIRM_REQUEST, payload);

        log.info("[agent-tool] 写操作等待确认, tool={}, userId={}, token={}",
                policy.name(), context.safeUserId(), token);
        return "{\"status\":\"PENDING_CONFIRM\",\"message\":\"已生成确认请求，等待用户确认后再执行\"}";
    }

    private boolean isConfirmed(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return false;
        }
        return Boolean.TRUE.equals(toolContext.getContext().get(Constant.CONFIRMED));
    }

    private String invoke(ToolPolicy policy, ToolCallback delegate, String toolInput, ToolContext toolContext)
            throws Exception {
        long timeoutMs = policy.timeoutMs() > 0 ? policy.timeoutMs() : aiProperties.getTool().getTimeoutMs();
        Future<String> future;
        try {
            future = TOOL_POOL.submit(() -> delegate.call(toolInput, toolContext));
        } catch (RejectedExecutionException e) {
            throw new IllegalStateException("工具调用排队已满，请稍后再试");
        }
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new IllegalStateException("执行超时（" + timeoutMs + "ms）");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof Exception exception) {
                throw exception;
            }
            throw new IllegalStateException(cause.getMessage(), cause);
        }
    }

    /**
     * 幂等键：
     * SESSION：userId + sessionId + tool + 入参哈希，同一次业务动作重试时命中同一条记录
     * BUSINESS：userId + tool + 入参哈希 + 时间窗口，跨会话去重；
     * 窗口外允许重新执行，避免订单关闭后用户永久无法再次下单
     */
    private String buildIdemKey(ToolPolicy policy, ChatContext context, String argsHash) {
        if (!policy.idempotent()) {
            // 非幂等工具也需要唯一键：用请求维度 + 随机串，只用于审计不会命中
            return StrUtil.format("{}_{}_{}", context.requestId(), policy.name(), IdUtil.fastSimpleUUID());
        }
        if (policy.idemScope() == IdemScope.BUSINESS) {
            long window = this.aiProperties.getTool().getBusinessIdemWindowSeconds();
            long bucket = System.currentTimeMillis() / 1000 / (window > 0 ? window : 600L);
            return SecureUtil.sha256(StrUtil.format("biz|{}|{}|{}|{}",
                    context.safeUserId(), policy.name(), argsHash, bucket));
        }
        return SecureUtil.sha256(StrUtil.format("{}|{}|{}|{}",
                context.safeUserId(), context.sessionId(), policy.name(), argsHash));
    }

    /**
     * 入参规范化：模型可能以不同键顺序生成同一个调用，先按 key 排序再哈希，
     * 否则语义相同的参数会得到不同幂等键
     */
    private String canonicalArgs(String toolInput) {
        if (StrUtil.isBlank(toolInput)) {
            return "";
        }
        try {
            Map<String, Object> args = this.objectMapper.readValue(toolInput, new TypeReference<Map<String, Object>>() {
            });
            return this.objectMapper.writeValueAsString(new TreeMap<>(args));
        } catch (Exception e) {
            // 非对象参数（数组、纯字符串）原样参与哈希
            return toolInput;
        }
    }

    private String truncate(String raw, int maxResultChars) {
        int max = maxResultChars > 0 ? maxResultChars : aiProperties.getTool().getMaxResultChars();
        if (raw == null || max <= 0 || raw.length() <= max) {
            return raw;
        }
        return raw.substring(0, max) + "...[结果已截断]";
    }

    private String error(String message) {
        return StrUtil.format("{\"error\":\"{}\"}", message);
    }
}
