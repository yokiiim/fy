package com.fy.learning.task;

import com.fy.ai.config.AIProperties;
import com.fy.ai.service.RemindExperimentService;
import com.fy.learning.service.LearningPlanService;
import com.fy.message.service.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 学习计划提醒去重测试：同一用户同一天最多一条，跨天可再次提醒
 */
class LearningPlanRemindTaskTest {

    private FakePlanService planService;
    private FakeMessageService messageService;
    private FakeExperimentService experimentService;
    private LearningPlanRemindTask task;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        this.planService = new FakePlanService();
        this.messageService = new FakeMessageService();

        ValueOperations<String, String> ops = mock(ValueOperations.class);
        Set<String> sent = new HashSet<>();
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(invocation -> sent.add(invocation.getArgument(0)));
        StringRedisTemplate template = new StringRedisTemplate() {
            @Override
            public ValueOperations<String, String> opsForValue() {
                return ops;
            }
        };
        this.experimentService = new FakeExperimentService();
        this.task = new LearningPlanRemindTask(this.planService, this.messageService,
                template, this.experimentService);
    }

    @Test
    @DisplayName("同一用户多条计划每天只提醒一次")
    void 同日去重() {
        this.planService.reminders = List.of(
                new LearningPlanService.PlanReminder(7L, 1L, "计划A", List.of("1-1")),
                new LearningPlanService.PlanReminder(7L, 2L, "计划B", List.of("2-1")));

        LocalDate day = LocalDate.of(2026, 11, 20);
        assertThat(this.task.remind(day)).isEqualTo(1);
        assertThat(this.messageService.contents).hasSize(1);

        // 同一天再扫描一次，不应重复发送
        assertThat(this.task.remind(day)).isZero();
        assertThat(this.messageService.contents).hasSize(1);
    }

    @Test
    @DisplayName("跨天可以再次提醒")
    void 跨天再提醒() {
        this.planService.reminders = List.of(
                new LearningPlanService.PlanReminder(7L, 1L, "计划A", List.of("1-1")));

        assertThat(this.task.remind(LocalDate.of(2026, 11, 20))).isEqualTo(1);
        assertThat(this.task.remind(LocalDate.of(2026, 11, 21))).isEqualTo(1);
        assertThat(this.messageService.contents).hasSize(2);
    }

    @Test
    @DisplayName("对照组只登记不发送提醒")
    void 对照组不发送() {
        this.experimentService.treatment = false;
        this.planService.reminders = List.of(
                new LearningPlanService.PlanReminder(7L, 1L, "计划A", List.of("1-1")));

        assertThat(this.task.remind(LocalDate.of(2026, 11, 20))).isZero();
        assertThat(this.messageService.contents).isEmpty();
    }

    private static class FakeExperimentService extends RemindExperimentService {

        private boolean treatment = true;

        private FakeExperimentService() {
            super(null, null, null, new AIProperties());
        }

        @Override
        public boolean assign(Long userId, LocalDate date, int planCount, int taskCount) {
            return this.treatment;
        }
    }

    private static class FakePlanService extends LearningPlanService {

        private List<PlanReminder> reminders = List.of();

        private FakePlanService() {
            super(null, null, null, null, null);
        }

        @Override
        public List<PlanReminder> pendingToday() {
            return this.reminders;
        }
    }

    private static class FakeMessageService extends MessageService {

        private final List<String> contents = new ArrayList<>();

        @Override
        public void send(Long fromUserId, Long toUserId, Integer type, String title, String content) {
            this.contents.add(content);
        }
    }
}
