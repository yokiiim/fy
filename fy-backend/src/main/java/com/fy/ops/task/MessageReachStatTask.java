package com.fy.ops.task;

import com.fy.ops.service.MessageReachService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每天 00:10 汇总前一天的提醒触达数据
 *
 * 当天数据可随时通过 /api/ops/message-reach 触发重算，日报写入幂等。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageReachStatTask {

    private final MessageReachService messageReachService;

    @Scheduled(cron = "0 10 0 * * ?")
    public void statYesterday() {
        this.messageReachService.refresh(LocalDate.now().minusDays(1));
    }
}
