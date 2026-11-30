package com.fy.support.task;

import com.fy.support.service.ServiceTicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 工单超时升级
 *
 * 超过 10 分钟仍无人认领的工单自动提为高优先级，并在流水里留痕，避免工单烂尾。
 * 与 OrderTimeoutTask 一样用 @Scheduled 轮询，单机 demo 不需要引入延迟队列。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ServiceTicketEscalateTask {

    /** 未认领超时时间（分钟） */
    private static final int TIMEOUT_MINUTES = 10;

    private final ServiceTicketService ticketService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void escalateUnclaimedTickets() {
        int escalated = this.ticketService.escalateUnclaimed(TIMEOUT_MINUTES);
        if (escalated > 0) {
            log.info("[ticket] 超时未认领工单自动升级 {} 张", escalated);
        }
    }
}
