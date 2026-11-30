package com.fy.learning.task;

import com.fy.ai.service.RemindExperimentService;
import com.fy.learning.service.LearningPlanService;
import com.fy.message.service.MessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 学习计划每日提醒
 *
 * 每分钟扫描一次，但用 Redis 的 setIfAbsent 按「用户 + 日期」去重，
 * 因此同一用户同一天最多收到一条提醒，扫描频率与提醒频率解耦。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LearningPlanRemindTask {

    private static final String KEY_PREFIX = "fy:ai:plan:push:";
    /** 消息里最多列出几个小节名，避免刷屏 */
    private static final int MAX_TASKS_IN_MESSAGE = 3;

    private final LearningPlanService learningPlanService;
    private final MessageService messageService;
    private final StringRedisTemplate redisTemplate;
    private final RemindExperimentService remindExperimentService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void remindToday() {
        int sent = this.remind(LocalDate.now());
        if (sent > 0) {
            log.info("[learning-plan] 今日学习提醒发送 {} 条", sent);
        }
    }

    /**
     * 扫描并发送；返回真正发出的条数，便于测试与观测
     */
    public int remind(LocalDate date) {
        List<LearningPlanService.PlanReminder> reminders = this.learningPlanService.pendingToday();
        // 先按用户归并：一个用户当天只发一条，把多个计划的任务合并
        Map<Long, List<LearningPlanService.PlanReminder>> byUser = reminders.stream()
                .collect(Collectors.groupingBy(LearningPlanService.PlanReminder::userId,
                        LinkedHashMap::new, Collectors.toList()));
        int sent = 0;
        for (Map.Entry<Long, List<LearningPlanService.PlanReminder>> entry : byUser.entrySet()) {
            Long userId = entry.getKey();
            List<LearningPlanService.PlanReminder> userReminders = entry.getValue();
            List<String> tasks = userReminders.stream()
                    .flatMap(reminder -> reminder.tasks().stream())
                    .toList();
            // 分组实验：对照组只登记不发送；实验关闭时恒为发送组
            if (!this.remindExperimentService.assign(userId, date, userReminders.size(), tasks.size())) {
                log.info("[learning-plan] 对照组跳过提醒 userId={}, date={}", userId, date);
                continue;
            }
            String key = KEY_PREFIX + userId + ":" + date;
            // TTL 两天：跨天后自然失效，也保留一点排查窗口
            Boolean first = this.redisTemplate.opsForValue().setIfAbsent(key, "1", Duration.ofDays(2));
            if (!Boolean.TRUE.equals(first)) {
                continue;
            }
            LearningPlanService.PlanReminder firstReminder = userReminders.get(0);
            LearningPlanService.PlanReminder merged = new LearningPlanService.PlanReminder(
                    userId, firstReminder.planId(), firstReminder.title(), tasks);
            this.messageService.send(null, userId, 1, "今日学习提醒", this.content(merged));
            sent++;
            log.info("[learning-plan] 发送提醒 userId={}, plans={}, tasks={}",
                    userId, userReminders.size(), tasks.size());
        }
        return sent;
    }

    private String content(LearningPlanService.PlanReminder reminder) {
        List<String> tasks = reminder.tasks();
        String joined = String.join("、", tasks.subList(0, Math.min(MAX_TASKS_IN_MESSAGE, tasks.size())));
        String more = tasks.size() > MAX_TASKS_IN_MESSAGE
                ? " 等 " + tasks.size() + " 个小节" : "";
        return "「" + reminder.title() + "」今天还有 " + joined + more + " 没完成，完成后进度会自动更新。";
    }
}
