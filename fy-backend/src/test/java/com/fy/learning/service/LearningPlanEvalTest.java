package com.fy.learning.service;

import com.fy.ai.entity.AiLearningPlanItem;
import com.fy.course.entity.CourseCatalogue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 学习计划合理性评测
 *
 * 计划由确定性算法生成，不需要 LLM-as-judge，评测的是「不变量」：
 * 天数收敛、任务全覆盖、顺序一致、无空日、每日负荷不超预算。
 * 报告写 target/learning-plan-eval.md。
 */
class LearningPlanEvalTest {

    private record EvalCase(String name, int sections, int requestedDays, int dailyMinutes) {
    }

    @Test
    @DisplayName("10 组计划参数全部满足合理性约束")
    void 评测计划合理性() throws IOException {
        List<EvalCase> cases = List.of(
                new EvalCase("标准 37 节 7 天", 37, 7, 60),
                new EvalCase("小节不足收敛", 4, 7, 60),
                new EvalCase("最小规模", 1, 1, 15),
                new EvalCase("3 天冲刺", 10, 3, 120),
                new EvalCase("一节一天", 30, 30, 30),
                new EvalCase("20 节一周", 20, 7, 90),
                new EvalCase("每天 25 分钟", 5, 5, 25),
                new EvalCase("大时长预算", 12, 4, 480),
                new EvalCase("50 节 30 天", 50, 30, 60),
                new EvalCase("高强度 2 天", 8, 2, 30));

        List<String> rows = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (EvalCase item : cases) {
            List<CourseCatalogue> sections = this.sections(item.sections());
            int days = Math.min(item.requestedDays(), item.sections());
            List<AiLearningPlanItem> plan = LearningPlanService.distribute(1L, sections, days, item.dailyMinutes());

            List<String> issues = this.check(item, sections, days, plan);
            if (!issues.isEmpty()) {
                failures.add(item.name() + " -> " + String.join("; ", issues));
            }
            rows.add(this.row(item, days, plan, issues.isEmpty()));
        }

        String report = this.report(rows, failures, cases.size());
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/learning-plan-eval.md"), report);

        assertThat(failures).as("计划合理性失败明细").isEmpty();
    }

    private List<String> check(EvalCase item, List<CourseCatalogue> sections, int days,
                               List<AiLearningPlanItem> plan) {
        List<String> issues = new ArrayList<>();
        if (plan.size() != sections.size()) {
            issues.add("任务数 " + plan.size() + " != 小节数 " + sections.size());
        }

        List<Long> actualIds = plan.stream().map(AiLearningPlanItem::getSectionId).toList();
        List<Long> expectedIds = sections.stream().map(CourseCatalogue::getId).toList();
        if (!actualIds.equals(expectedIds)) {
            issues.add("小节顺序与课程目录不一致");
        }

        Map<Integer, List<AiLearningPlanItem>> byDay = new TreeMap<>();
        for (AiLearningPlanItem planItem : plan) {
            byDay.computeIfAbsent(planItem.getDayIndex(), k -> new ArrayList<>()).add(planItem);
        }
        Set<Integer> expectedDays = IntStream.rangeClosed(1, days).boxed()
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!byDay.keySet().equals(expectedDays)) {
            issues.add("存在空任务日，实际天数 " + byDay.keySet());
        }

        byDay.forEach((day, dayItems) -> {
            int minutes = dayItems.stream().mapToInt(AiLearningPlanItem::getTargetMinutes).sum();
            int budget = Math.max(item.dailyMinutes(), dayItems.size() * 5);
            if (minutes > budget) {
                issues.add("第 " + day + " 天时长 " + minutes + " 超出预算 " + budget);
            }
            boolean tooShort = dayItems.stream().anyMatch(i -> i.getTargetMinutes() < 5);
            if (tooShort) {
                issues.add("第 " + day + " 天存在少于 5 分钟的任务");
            }
        });
        return issues;
    }

    private String row(EvalCase item, int days, List<AiLearningPlanItem> plan, boolean pass) {
        Map<Integer, List<AiLearningPlanItem>> byDay = new TreeMap<>();
        for (AiLearningPlanItem planItem : plan) {
            byDay.computeIfAbsent(planItem.getDayIndex(), k -> new ArrayList<>()).add(planItem);
        }
        String distribution = byDay.values().stream()
                .map(List::size).map(String::valueOf).collect(Collectors.joining("/"));
        String minutes = byDay.values().stream()
                .map(list -> list.stream().mapToInt(AiLearningPlanItem::getTargetMinutes).sum())
                .map(String::valueOf).collect(Collectors.joining("/"));
        return "| " + item.name() + " | " + item.sections() + " | " + item.requestedDays() + " | " + days
                + " | " + distribution + " | " + minutes + " | " + (pass ? "PASS" : "FAIL") + " |";
    }

    private String report(List<String> rows, List<String> failures, int total) {
        StringBuilder builder = new StringBuilder();
        builder.append("# 学习计划合理性评测报告\n\n");
        builder.append("- 用例数：").append(total).append("\n");
        builder.append("- 通过：").append(total - failures.size()).append("\n");
        builder.append("- 通过率：").append(String.format("%.1f%%", (total - failures.size()) * 100.0 / total)).append("\n\n");
        builder.append("| 用例 | 小节数 | 请求天数 | 实际天数 | 每日任务分布 | 每日分钟 | 结果 |\n");
        builder.append("| --- | --- | --- | --- | --- | --- | --- |\n");
        rows.forEach(row -> builder.append(row).append("\n"));
        if (!failures.isEmpty()) {
            builder.append("\n## 失败明细\n\n");
            failures.forEach(failure -> builder.append("- ").append(failure).append("\n"));
        }
        return builder.toString();
    }

    private List<CourseCatalogue> sections(int count) {
        List<CourseCatalogue> sections = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            CourseCatalogue section = new CourseCatalogue();
            section.setId(1000L + i);
            section.setName("1-" + i + " 小节");
            sections.add(section);
        }
        return sections;
    }
}
