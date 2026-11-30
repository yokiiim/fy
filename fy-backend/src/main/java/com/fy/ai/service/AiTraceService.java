package com.fy.ai.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.ai.context.ChatContext;
import com.fy.ai.entity.AiToolCall;
import com.fy.ai.entity.AiTrace;
import com.fy.ai.mapper.AiToolCallMapper;
import com.fy.ai.mapper.AiTraceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * AI 链路落库：每次模型调用一行 trace
 * 落库失败只打日志，不允许影响主链路
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiTraceService {

    private static final int ERROR_MAX_LENGTH = 480;

    private final AiTraceMapper traceMapper;
    private final AiToolCallMapper toolCallMapper;

    public void record(ChatContext context,
                       String agentType,
                       String model,
                       Integer promptTokens,
                       Integer completionTokens,
                       long latencyMs,
                       String status,
                       String errorMsg) {
        try {
            AiTrace trace = new AiTrace();
            trace.setRequestId(context.requestId());
            trace.setSessionId(context.sessionId());
            trace.setUserId(context.safeUserId());
            trace.setAgentType(agentType);
            trace.setModel(model);
            trace.setPromptTokens(promptTokens);
            trace.setCompletionTokens(completionTokens);
            trace.setLatencyMs((int) latencyMs);
            trace.setToolCalls(this.countToolCalls(context.requestId()));
            trace.setStatus(status);
            trace.setErrorMsg(StrUtil.maxLength(errorMsg, ERROR_MAX_LENGTH));
            traceMapper.insert(trace);
        } catch (Exception e) {
            log.warn("[ai-trace] 落库失败, requestId={}, error={}", context.requestId(), e.getMessage());
        }
    }

    private int countToolCalls(String requestId) {
        Long count = toolCallMapper.selectCount(new LambdaQueryWrapper<AiToolCall>()
                .eq(AiToolCall::getRequestId, requestId));
        return count == null ? 0 : count.intValue();
    }
}
