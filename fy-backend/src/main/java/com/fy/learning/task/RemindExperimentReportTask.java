package com.fy.learning.task;

import com.fy.ai.config.AIProperties;
import com.fy.ai.service.RemindExperimentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

/**
 * 提醒分组实验日报
 *
 * 每天凌晨回填昨日完成数并打一条分组统计日志：
 * 发送组 vs 对照组的任务完成率差，就是提醒的增量效果。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RemindExperimentReportTask {

    private final RemindExperimentService remindExperimentService;
    private final AIProperties aiProperties;

    @Scheduled(cron = "0 10 1 * * ?")
    public void reportYesterday() {
        if (!this.aiProperties.getPlan().getRemindExperiment().isEnabled()) {
            return;
        }
        Map<String, Object> report = this.remindExperimentService.report(LocalDate.now().minusDays(1));
        log.info("[remind-experiment] 日报 {}", report);
    }
}
