package com.fy.ai.task;

import com.fy.ai.service.AiToolCallService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 工具调用状态收口
 *
 * 写工具执行中途进程退出会留下 PENDING 记录，之后既不会成功也不会失败，
 * 幂等查询还会一直返回「正在处理中」。定时把超时的 PENDING 标记 FAILED，
 * 只改状态、不重放，避免重启后自动重复执行写操作。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ToolCallReconcileTask {

    /** 超过该时长仍为 PENDING 视为中断 */
    private static final int TIMEOUT_MINUTES = 5;

    private final AiToolCallService toolCallService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void reconcile() {
        int count = this.toolCallService.reconcilePending(
                LocalDateTime.now().minusMinutes(TIMEOUT_MINUTES));
        if (count > 0) {
            log.warn("[ai-tool] PENDING 扫尾完成，标记 FAILED {} 条", count);
        }
    }
}
