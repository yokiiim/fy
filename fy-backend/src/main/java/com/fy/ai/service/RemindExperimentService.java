package com.fy.ai.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.ai.config.AIProperties;
import com.fy.ai.entity.AiLearningPlan;
import com.fy.ai.entity.AiLearningPlanItem;
import com.fy.ai.entity.AiRemindAssignment;
import com.fy.ai.mapper.AiLearningPlanItemMapper;
import com.fy.ai.mapper.AiLearningPlanMapper;
import com.fy.ai.mapper.AiRemindAssignmentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习提醒分组实验
 *
 * 1. 按 userId 稳定分桶：TREATMENT 发提醒，CONTROL 不发
 * 2. 同一用户同一天只登记一次，保证分组不会中途漂移
 * 3. 日报按组汇总任务完成率，用于评估提醒的增量效果
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RemindExperimentService {

    public static final String TREATMENT = "TREATMENT";
    public static final String CONTROL = "CONTROL";

    private final AiRemindAssignmentMapper assignmentMapper;
    private final AiLearningPlanMapper planMapper;
    private final AiLearningPlanItemMapper itemMapper;
    private final AIProperties aiProperties;

    /**
     * 登记分组并返回是否给该用户发送提醒；实验关闭时恒为 true
     */
    public boolean assign(Long userId, LocalDate date, int planCount, int taskCount) {
        AIProperties.Plan.RemindExperiment config = this.aiProperties.getPlan().getRemindExperiment();
        if (!config.isEnabled()) {
            return true;
        }
        // 已登记则直接复用当天分组：既避免每分钟重复写库，也保证分组不会中途漂移
        AiRemindAssignment existing = this.assignmentMapper.selectOne(
                new LambdaQueryWrapper<AiRemindAssignment>()
                        .eq(AiRemindAssignment::getUserId, userId)
                        .eq(AiRemindAssignment::getAssignDate, date));
        if (existing != null) {
            return TREATMENT.equals(existing.getGroupCode());
        }
        String group = this.groupOf(userId, config.getTreatmentPercent());
        AiRemindAssignment assignment = new AiRemindAssignment();
        assignment.setUserId(userId);
        assignment.setAssignDate(date);
        assignment.setGroupCode(group);
        assignment.setPlanCount(planCount);
        assignment.setTaskCount(taskCount);
        assignment.setCompletedCount(0);
        try {
            this.assignmentMapper.insert(assignment);
        } catch (DuplicateKeyException e) {
            // 唯一键 uk_user_date 兜底：同一天重复扫描不重复登记
        }
        return TREATMENT.equals(group);
    }

    /**
     * 稳定分桶：同一个用户在同一天永远落在同一组
     */
    String groupOf(Long userId, int treatmentPercent) {
        int percent = Math.max(0, Math.min(100, treatmentPercent));
        int bucket = Math.floorMod(Long.hashCode(userId), 100);
        return bucket < percent ? TREATMENT : CONTROL;
    }

    /**
     * 某日实验日报：只回填当日完成数，并汇总两组完成率
     */
    public Map<String, Object> report(LocalDate date) {
        List<AiRemindAssignment> rows = this.assignmentMapper.selectList(
                new LambdaQueryWrapper<AiRemindAssignment>()
                        .eq(AiRemindAssignment::getAssignDate, date));
        Map<String, int[]> aggregate = new LinkedHashMap<>();
        for (AiRemindAssignment row : rows) {
            int completed = this.completedCount(row.getUserId(), date);
            row.setCompletedCount(completed);
            this.assignmentMapper.updateById(row);

            int[] bucket = aggregate.computeIfAbsent(row.getGroupCode(), key -> new int[3]);
            bucket[0]++;
            bucket[1] += row.getTaskCount() == null ? 0 : row.getTaskCount();
            bucket[2] += completed;
        }

        List<Map<String, Object>> groups = aggregate.entrySet().stream().map(entry -> {
            Map<String, Object> group = new LinkedHashMap<>();
            int users = entry.getValue()[0];
            int tasks = entry.getValue()[1];
            int completed = entry.getValue()[2];
            group.put("group", entry.getKey());
            group.put("users", users);
            group.put("tasks", tasks);
            group.put("completed", completed);
            group.put("completionRate", tasks == 0 ? 0D : Math.round(completed * 10000D / tasks) / 100D);
            return group;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date.toString());
        result.put("groups", groups);
        return result;
    }

    /**
     * 当日完成数：统计该用户所有计划在当天完成的小节
     */
    private int completedCount(Long userId, LocalDate date) {
        List<AiLearningPlan> plans = this.planMapper.selectList(
                new LambdaQueryWrapper<AiLearningPlan>().eq(AiLearningPlan::getUserId, userId));
        if (plans.isEmpty()) {
            return 0;
        }
        List<Long> planIds = plans.stream().map(AiLearningPlan::getId).toList();
        Long count = this.itemMapper.selectCount(new LambdaQueryWrapper<AiLearningPlanItem>()
                .in(AiLearningPlanItem::getPlanId, planIds)
                .ge(AiLearningPlanItem::getFinishTime, date.atStartOfDay())
                .lt(AiLearningPlanItem::getFinishTime, date.plusDays(1).atStartOfDay()));
        return count == null ? 0 : count.intValue();
    }
}
