package com.fy.ai.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fy.ai.context.ChatContext;
import com.fy.ai.entity.AiToolCall;
import com.fy.ai.mapper.AiToolCallMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 工具调用记录：幂等键查询 + 状态流转
 * 状态：PENDING（已占位，尚未完成）→ SUCCESS / FAILED
 */
@Service
@RequiredArgsConstructor
public class AiToolCallService {

    private static final int ERROR_MAX_LENGTH = 480;

    private final AiToolCallMapper toolCallMapper;

    public AiToolCall find(String idemKey) {
        return toolCallMapper.selectOne(new LambdaQueryWrapper<AiToolCall>()
                .eq(AiToolCall::getIdemKey, idemKey));
    }

    /**
     * 占位：先写入 PENDING，唯一索引保证同一幂等键只有一条
     */
    public Long start(ChatContext context, String toolName, String argsHash, String idemKey) {
        AiToolCall call = new AiToolCall();
        call.setRequestId(context.requestId());
        call.setSessionId(context.sessionId());
        call.setUserId(context.safeUserId());
        call.setToolName(toolName);
        call.setArgsHash(argsHash);
        call.setIdemKey(idemKey);
        call.setStatus("PENDING");
        toolCallMapper.insert(call);
        return call.getId();
    }

    /**
     * 失败记录允许重试：复用同一行重置为 PENDING
     *
     * 业务校验失败（如「尚未购买」）与系统异常不同，前者在用户补齐条件后必须能再次执行；
     * 返回 null 表示该行已被并发重试占用，调用方按「处理中」响应。
     */
    public Long reclaim(Long id, ChatContext context) {
        int updated = toolCallMapper.update(null, new LambdaUpdateWrapper<AiToolCall>()
                .eq(AiToolCall::getId, id)
                .eq(AiToolCall::getStatus, "FAILED")
                .set(AiToolCall::getStatus, "PENDING")
                .set(AiToolCall::getRequestId, context.requestId())
                .set(AiToolCall::getSessionId, context.sessionId())
                .set(AiToolCall::getResultJson, null)
                .set(AiToolCall::getErrorMsg, null)
                .set(AiToolCall::getCostMs, null));
        return updated > 0 ? id : null;
    }

    public void success(Long id, String resultJson, int costMs) {
        this.finish(id, "SUCCESS", resultJson, costMs, null);
    }

    public void failed(Long id, String errorMsg, int costMs) {
        this.finish(id, "FAILED", null, costMs, errorMsg);
    }

    /**
     * PENDING 扫尾：进程中断留下的占位记录只收口状态，不自动重放写操作，避免二次副作用
     */
    public int reconcilePending(LocalDateTime deadline) {
        return toolCallMapper.update(null, new LambdaUpdateWrapper<AiToolCall>()
                .eq(AiToolCall::getStatus, "PENDING")
                .lt(AiToolCall::getCreateTime, deadline)
                .set(AiToolCall::getStatus, "FAILED")
                .set(AiToolCall::getErrorMsg, "执行中中断：服务重启或进程退出，状态已收口，未自动重放"));
    }

    private void finish(Long id, String status, String resultJson, int costMs, String errorMsg) {
        if (id == null) {
            return;
        }
        toolCallMapper.update(null, new LambdaUpdateWrapper<AiToolCall>()
                .eq(AiToolCall::getId, id)
                .set(AiToolCall::getStatus, status)
                .set(AiToolCall::getResultJson, resultJson)
                .set(AiToolCall::getCostMs, costMs)
                .set(AiToolCall::getErrorMsg, StrUtil.maxLength(errorMsg, ERROR_MAX_LENGTH)));
    }
}
