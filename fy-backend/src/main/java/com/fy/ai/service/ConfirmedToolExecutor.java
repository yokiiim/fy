package com.fy.ai.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.tool.AgentToolRegistrar;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * 已确认写操作的执行入口
 *
 * 令牌只负责「证明用户同意过」，真正的工具名与入参从服务端令牌记录还原，
 * 前端无法篡改将要执行的动作。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfirmedToolExecutor {

    private final AgentToolRegistrar toolRegistrar;
    private final AiConfirmService confirmService;

    private final AiSessionService aiSessionService;
    private final ObjectMapper objectMapper;

    public Map<String, Object> confirm(String token, ChatContext context) {
        // 同一令牌重复确认（首次响应丢失、用户重试）直接回放，不重复执行、不重复写会话
        Map<String, Object> cached = this.confirmService.cachedResult(token, context.safeUserId());
        if (cached != null) {
            log.info("[ai-confirm] 令牌已执行，回放结果 token={}, userId={}", token, context.safeUserId());
            return cached;
        }

        AiConfirmService.PendingConfirm pending = this.confirmService.consume(token, context.safeUserId());

        Map<String, Object> toolContext = new HashMap<>();
        toolContext.put(Constant.USER_ID, pending.userId());
        toolContext.put(Constant.ROLE, context.role());
        toolContext.put(Constant.SESSION_ID, pending.sessionId());
        toolContext.put(Constant.REQUEST_ID, IdUtil.fastSimpleUUID());
        toolContext.put(Constant.CONFIRMED, true);

        String raw = this.toolRegistrar.executeConfirmed(pending.toolName(), pending.toolInput(), toolContext);
        log.info("[ai-confirm] 执行完成 tool={}, userId={}", pending.toolName(), pending.userId());

        Object parsed = this.parse(raw);
        this.recordToSession(pending, context, parsed);

        Map<String, Object> result = new HashMap<>();
        result.put("toolName", pending.toolName());
        result.put("result", parsed);
        // 缓存执行结果：同一令牌重试时回放，避免「已建单却提示确认失效」
        this.confirmService.cacheResult(token, pending.userId(), result);
        return result;
    }

    /**
     * 确认结果写入会话消息：前端刷新后仍能在聊天记录里看到「订单已创建」
     * 落库失败只记日志，不回滚已经成功的业务操作
     */
    private void recordToSession(AiConfirmService.PendingConfirm pending, ChatContext context, Object result) {
        ChatContext confirmContext = new ChatContext(pending.userId(), context.role(),
                pending.sessionId(), IdUtil.fastSimpleUUID());
        try {
            this.aiSessionService.recordAssistantAnswer(confirmContext, null, null,
                    this.confirmMessage(pending.toolName(), result));
        } catch (Exception e) {
            log.warn("[ai-confirm] 确认结果落库失败 tool={}, error={}", pending.toolName(), e.getMessage());
        }
    }

    private String confirmMessage(String toolName, Object result) {
        if (result instanceof Map<?, ?> map) {
            Object error = map.get("error");
            if (error != null) {
                return "操作未完成：" + error;
            }
            Object tip = map.get("tip");
            String text = tip == null ? "已执行操作：" + toolName : String.valueOf(tip);
            Object orderId = map.get("orderId");
            return orderId == null ? text : text + "（订单号：" + orderId + "）";
        }
        return "已执行操作：" + toolName;
    }

    private Object parse(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return this.objectMapper.readValue(raw, Object.class);
        } catch (JsonProcessingException e) {
            // 非 JSON 结果原样返回，前端按字符串展示
            return raw;
        }
    }
}
