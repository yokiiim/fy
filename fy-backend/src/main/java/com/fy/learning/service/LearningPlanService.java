
package com.fy.learning.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fy.ai.entity.AiLearningPlan;
import com.fy.ai.entity.AiLearningPlanItem;
import com.fy.ai.mapper.AiLearningPlanItemMapper;
import com.fy.ai.mapper.AiLearningPlanMapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseCatalogue;
import com.fy.course.mapper.CourseCatalogueMapper;
import com.fy.course.service.CourseService;
import com.fy.learning.event.LearningProgressEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 学习计划：把已购课程的小节按天均分，生成可逐日推进的计划
 *
 * P4-1 只做「生成 + 查询」，断点推进与定时提醒在 P4-2 / P4-3。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LearningPlanService {

    private static final int DEFAULT_DAYS = 7;
    private static final int DEFAULT_DAILY_MINUTES = 60;
    private static final int MAX_DAYS = 30;
    private static final int MIN_DAILY_MINUTES = 15;
    private static final int MAX_DAILY_MINUTES = 480;
    private static final int SECTION_NAME_MAX_LENGTH = 24;
    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_FINISHED = 2;

    private final AiLearningPlanMapper planMapper;
    private final AiLearningPlanItemMapper itemMapper;
    private final CourseCatalogueMapper catalogueMapper;
    private final CourseService courseService;
    private final LearningService learningService;

    /**
     * 生成学习计划：天数不能超过小节数，保证每天都有任务
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(Long userId, Long courseId, Integer days, Integer dailyMinutes,
                                      String startDate) {
        if (courseId == null) {
            throw new BizException("请指定要制定计划的课程");
        }
        int planDays = days == null ? DEFAULT_DAYS : days;
        if (planDays < 1 || planDays > MAX_DAYS) {
            throw new BizException("计划天数需在 1-" + MAX_DAYS + " 天之间");
        }
        int minutes = dailyMinutes == null ? DEFAULT_DAILY_MINUTES : dailyMinutes;
        if (minutes < MIN_DAILY_MINUTES || minutes > MAX_DAILY_MINUTES) {
            throw new BizException("每天学习时长需在 " + MIN_DAILY_MINUTES + "-" + MAX_DAILY_MINUTES + " 分钟之间");
        }
        LocalDate start = this.parseDate(startDate);

        if (!this.learningService.hasPurchased(userId, courseId)) {
            throw new BizException("尚未购买该课程，购买后才能制定学习计划");
        }

        AiLearningPlan active = this.findActive(userId, courseId);
        if (active != null) {
            return this.summary(active, "该课程已有进行中的学习计划，未重复创建");
        }

        Course course = this.courseService.getById(courseId);
        List<CourseCatalogue> sections = this.sections(courseId);
        if (sections.isEmpty()) {
            throw new BizException("该课程还没有可学习的小节，暂时无法制定计划");
        }

        // 小节数少于计划天数时按小节数收敛，避免出现「空任务日」
        int effectiveDays = Math.min(planDays, sections.size());
        AiLearningPlan plan = new AiLearningPlan();
        plan.setId(IdUtil.getSnowflakeNextId());
        plan.setUserId(userId);
        plan.setCourseId(courseId);
        plan.setTitle(course.getName() + " · " + effectiveDays + " 天学习计划");
        plan.setDays(effectiveDays);
        plan.setDailyMinutes(minutes);
        plan.setStartDate(start);
        plan.setStatus(STATUS_ACTIVE);
        plan.setCursorDay(1);
        this.planMapper.insert(plan);

        this.saveItems(plan, sections, minutes);
        log.info("[learning-plan] 生成计划 planId={}, userId={}, courseId={}, days={}, sections={}",
                plan.getId(), userId, courseId, effectiveDays, sections.size());
        return this.summary(plan, "学习计划已生成，按每天任务推进即可");
    }

    /**
     * 学习进度事件：小节学完后标记计划任务，并把 cursor_day 推到下一个未完成小节
     *
     * 断点续跑不需要额外状态表：cursor_day 与 item.status 就是检查点，
     * 服务重启后重新查询即可还原「该从第几天继续」。
     */
    @EventListener
    public void onProgress(LearningProgressEvent event) {
        if (event == null || !event.finished()) {
            return;
        }
        AiLearningPlan plan = this.findActive(event.userId(), event.courseId());
        if (plan == null) {
            return;
        }

        int updated = this.itemMapper.update(null, new LambdaUpdateWrapper<AiLearningPlanItem>()
                .eq(AiLearningPlanItem::getPlanId, plan.getId())
                .eq(AiLearningPlanItem::getSectionId, event.sectionId())
                .eq(AiLearningPlanItem::getStatus, 0)
                .set(AiLearningPlanItem::getStatus, 1)
                .set(AiLearningPlanItem::getFinishTime, LocalDateTime.now()));
        if (updated == 0) {
            // 该小节不在计划里或已经完成，不重复推进
            return;
        }

        AiLearningPlanItem next = this.itemMapper.selectOne(new LambdaQueryWrapper<AiLearningPlanItem>()
                .eq(AiLearningPlanItem::getPlanId, plan.getId())
                .eq(AiLearningPlanItem::getStatus, 0)
                .orderByAsc(AiLearningPlanItem::getDayIndex)
                .orderByAsc(AiLearningPlanItem::getId)
                .last("LIMIT 1"));
        if (next == null) {
            plan.setStatus(STATUS_FINISHED);
            plan.setCursorDay(plan.getDays());
        } else {
            plan.setStatus(STATUS_ACTIVE);
            plan.setCursorDay(next.getDayIndex());
        }
        this.planMapper.updateById(plan);
        log.info("[learning-plan] 任务完成 planId={}, sectionId={}, cursorDay={}, status={}",
                plan.getId(), event.sectionId(), plan.getCursorDay(), plan.getStatus());
    }

    /**
     * 今日待提醒：进行中且已到开始日期的计划，cursor_day 里还有未完成小节
     */
    public List<PlanReminder> pendingToday() {
        List<AiLearningPlan> plans = this.planMapper.selectList(new LambdaQueryWrapper<AiLearningPlan>()
                .eq(AiLearningPlan::getStatus, STATUS_ACTIVE)
                .le(AiLearningPlan::getStartDate, LocalDate.now()));
        List<PlanReminder> reminders = new ArrayList<>();
        for (AiLearningPlan plan : plans) {
            // 提前完成一天任务后 cursor 会指向下一天，此时不能把明天任务当成「今日」提醒
            if (!this.dueToday(plan)) {
                continue;
            }
            List<AiLearningPlanItem> tasks = this.itemMapper.selectList(new LambdaQueryWrapper<AiLearningPlanItem>()
                    .eq(AiLearningPlanItem::getPlanId, plan.getId())
                    .eq(AiLearningPlanItem::getDayIndex, plan.getCursorDay())
                    .eq(AiLearningPlanItem::getStatus, 0)
                    .orderByAsc(AiLearningPlanItem::getId));
            if (tasks.isEmpty()) {
                continue;
            }
            reminders.add(new PlanReminder(plan.getUserId(), plan.getId(), plan.getTitle(),
                    tasks.stream().map(AiLearningPlanItem::getSectionName).toList()));
        }
        return reminders;
    }

    /**
     * 待提醒的计划快照，供定时任务发送站内消息
     */
    public record PlanReminder(Long userId, Long planId, String title, List<String> tasks) {
    }

    /**
     * 查询进行中的计划；不传课程时取最近创建的一条
     */
    public Map<String, Object> current(Long userId, Long courseId) {
        AiLearningPlan plan = this.findActive(userId, courseId);
        if (plan == null) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("plan", null);
            empty.put("tip", "当前没有进行中的学习计划");
            return empty;
        }
        return this.summary(plan, "当前进行中的学习计划");
    }

    /**
     * 按天均分小节，余数优先分给前面的天；每天时长再均分到小节
     */
    private void saveItems(AiLearningPlan plan, List<CourseCatalogue> sections, int dailyMinutes) {
        for (AiLearningPlanItem item : distribute(plan.getId(), sections, plan.getDays(), dailyMinutes)) {
            this.itemMapper.insert(item);
        }
    }

    /**
     * 纯函数：只做分配，不落库，便于评测与单测
     *
     * @param days 实际天数（调用方保证 <= 小节数）
     */
    static List<AiLearningPlanItem> distribute(long planId, List<CourseCatalogue> sections,
                                               int days, int dailyMinutes) {
        int base = sections.size() / days;
        int remainder = sections.size() % days;
        int index = 0;
        List<AiLearningPlanItem> items = new ArrayList<>(sections.size());
        for (int day = 1; day <= days; day++) {
            int count = base + (day <= remainder ? 1 : 0);
            int perMinutes = Math.max(5, dailyMinutes / count);
            for (int i = 0; i < count; i++) {
                CourseCatalogue section = sections.get(index++);
                AiLearningPlanItem item = new AiLearningPlanItem();
                item.setPlanId(planId);
                item.setDayIndex(day);
                item.setSectionId(section.getId());
                item.setSectionName(section.getName());
                item.setTargetMinutes(perMinutes);
                item.setStatus(0);
                items.add(item);
            }
        }
        return items;
    }

    private Map<String, Object> summary(AiLearningPlan plan, String tip) {
        List<AiLearningPlanItem> items = this.itemMapper.selectList(new LambdaQueryWrapper<AiLearningPlanItem>()
                .eq(AiLearningPlanItem::getPlanId, plan.getId())
                .orderByAsc(AiLearningPlanItem::getDayIndex)
                .orderByAsc(AiLearningPlanItem::getId));

        Map<Integer, List<AiLearningPlanItem>> byDay = new TreeMap<>();
        for (AiLearningPlanItem item : items) {
            byDay.computeIfAbsent(item.getDayIndex(), k -> new ArrayList<>()).add(item);
        }
        List<Map<String, Object>> schedule = new ArrayList<>();
        byDay.forEach((day, dayItems) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("day", day);
            row.put("sections", dayItems.stream()
                    .map(i -> StrUtil.maxLength(i.getSectionName(), SECTION_NAME_MAX_LENGTH))
                    .toList());
            row.put("done", dayItems.stream().allMatch(i -> i.getStatus() != null && i.getStatus() == 1));
            schedule.add(row);
        });

        int completed = (int) items.stream()
                .filter(i -> i.getStatus() != null && i.getStatus() == 1)
                .count();
        // cursor_day 对应的日历日到了才算「今天该学」；提前完成时顺延为 nextTasks
        boolean todayDue = this.dueToday(plan);
        List<String> cursorTasks = items.stream()
                .filter(i -> Objects.equals(i.getDayIndex(), plan.getCursorDay()))
                .filter(i -> i.getStatus() == null || i.getStatus() == 0)
                .map(AiLearningPlanItem::getSectionName)
                .toList();
        List<String> todayTasks = todayDue ? cursorTasks : List.of();
        List<String> nextTasks = todayDue ? List.of() : cursorTasks;
        if (!todayDue && plan.getStatus() != null && plan.getStatus() == STATUS_ACTIVE
                && "当前进行中的学习计划".equals(tip)) {
            tip = "今日任务已完成，可以继续预习下一天内容";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        // 雪花 ID 超出 JS 安全整数范围，按字符串返回
        result.put("planId", String.valueOf(plan.getId()));
        result.put("title", plan.getTitle());
        result.put("days", plan.getDays());
        result.put("dailyMinutes", plan.getDailyMinutes());
        result.put("startDate", plan.getStartDate() == null ? null : plan.getStartDate().toString());
        result.put("status", plan.getStatus());
        result.put("cursorDay", plan.getCursorDay());
        result.put("completedCount", completed);
        result.put("sectionCount", items.size());
        result.put("todayDue", todayDue);
        result.put("todayTasks", todayTasks);
        result.put("nextTasks", nextTasks);
        result.put("schedule", schedule);
        result.put("tip", tip);
        return result;
    }

    /**
     * cursor_day 对应的日期是否已到：startDate 缺省视为立即到期
     */
    private boolean dueToday(AiLearningPlan plan) {
        if (plan.getStartDate() == null) {
            return true;
        }
        int cursor = plan.getCursorDay() == null ? 1 : Math.max(1, plan.getCursorDay());
        return !plan.getStartDate().plusDays(cursor - 1L).isAfter(LocalDate.now());
    }

    private AiLearningPlan findActive(Long userId, Long courseId) {
        LambdaQueryWrapper<AiLearningPlan> wrapper = new LambdaQueryWrapper<AiLearningPlan>()
                .eq(AiLearningPlan::getUserId, userId)
                .eq(AiLearningPlan::getStatus, STATUS_ACTIVE)
                .orderByDesc(AiLearningPlan::getId)
                .last("LIMIT 1");
        if (courseId != null) {
            wrapper.eq(AiLearningPlan::getCourseId, courseId);
        }
        return this.planMapper.selectOne(wrapper);
    }

    private List<CourseCatalogue> sections(Long courseId) {
        return this.catalogueMapper.selectList(new LambdaQueryWrapper<CourseCatalogue>()
                .eq(CourseCatalogue::getCourseId, courseId)
                .eq(CourseCatalogue::getCataType, 2)
                .orderByAsc(CourseCatalogue::getSort)
                .orderByAsc(CourseCatalogue::getId));
    }

    private LocalDate parseDate(String startDate) {
        if (StrUtil.isBlank(startDate)) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(startDate.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("开始日期格式应为 yyyy-MM-dd");
        }
    }
}
