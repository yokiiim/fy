package com.fy.ai.eval;

import cn.hutool.core.convert.Convert;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.ai.config.AIProperties;
import com.fy.ai.rag.KnowledgeBaseService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RAG 检索评测：跑 golden set，输出命中率、MRR、拒答准确率与失败明细。
 *
 * 只用检索与拒答决策，不调用对话模型，成本仅为问题向量化。
 *
 * 运行前提：
 *   1. 本地 MySQL / Redis 已启动（使用 application.yml 的配置）
 *   2. 环境变量 DASHSCOPE_API_KEY 已设置（建索引与问题向量化都要用）
 *
 * 命令：
 *   mvn test -Dtest=RagEvalIT -Deval.enabled=true
 *   mvn test -Dtest=RagEvalIT -Deval.enabled=true -Deval.minHitRate=0.8
 *
 * 报告输出：target/rag-eval-report.md
 */
@SpringBootTest
@EnabledIfSystemProperty(named = "eval.enabled", matches = "true")
@EnabledIfEnvironmentVariable(named = "DASHSCOPE_API_KEY", matches = ".+")
class RagEvalIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    @Autowired
    private AIProperties aiProperties;

    @Test
    void 评测RAG检索质量() throws Exception {
        List<EvalCase> cases = this.loadCases();
        assertThat(cases).as("golden set 不能为空").isNotEmpty();
        assertThat(this.knowledgeBaseService.docCount())
                .as("知识库索引为空：请确认数据库有已上架课程，且 DASHSCOPE_API_KEY 可用")
                .isPositive();

        int answerable = 0;
        int hits = 0;
        int falseRefusals = 0;
        int negative = 0;
        int correctRefusals = 0;
        double reciprocalRankSum = 0;
        long totalLatencyMs = 0;
        List<String> failures = new ArrayList<>();

        for (EvalCase evalCase : cases) {
            long start = System.nanoTime();
            List<Document> documents = this.knowledgeBaseService.search(evalCase.question());
            long latencyMs = (System.nanoTime() - start) / 1_000_000;
            totalLatencyMs += latencyMs;

            // 与 LearningAgent 一致的拒答判定：无命中，或问题术语未被召回片段覆盖
            boolean refused = documents.isEmpty()
                    || !this.knowledgeBaseService.uncoveredTerms(evalCase.question(), documents).isEmpty();

            if (evalCase.answerable()) {
                answerable++;
                int rank = this.rankOf(documents, evalCase.expectedCourseIds());
                if (rank > 0) {
                    hits++;
                    reciprocalRankSum += 1.0 / rank;
                }
                if (refused) {
                    falseRefusals++;
                }
                if (rank == 0) {
                    failures.add(this.failureRow(evalCase, documents, refused, latencyMs, "未命中正确课程"));
                } else if (refused) {
                    failures.add(this.failureRow(evalCase, documents, true, latencyMs, "命中但被术语覆盖拒答"));
                }
            } else {
                negative++;
                if (refused) {
                    correctRefusals++;
                } else {
                    failures.add(this.failureRow(evalCase, documents, false, latencyMs, "应拒答却召回"));
                }
            }
        }

        double hitRate = answerable == 0 ? 0 : (double) hits / answerable;
        double mrr = answerable == 0 ? 0 : reciprocalRankSum / answerable;
        double falseRefusalRate = answerable == 0 ? 0 : (double) falseRefusals / answerable;
        double refuseAccuracy = negative == 0 ? 0 : (double) correctRefusals / negative;
        long avgLatency = cases.isEmpty() ? 0 : totalLatencyMs / cases.size();

        this.writeReport(cases, answerable, negative, hitRate, mrr, falseRefusalRate,
                refuseAccuracy, avgLatency, failures);

        System.out.printf("%n[RAG-EVAL] 文档数=%d, 用例=%d, 命中率=%.2f%%, MRR=%.3f, "
                        + "误拒率=%.2f%%, 拒答准确率=%.2f%%, 平均耗时=%dms%n",
                this.knowledgeBaseService.docCount(), cases.size(), hitRate * 100, mrr,
                falseRefusalRate * 100, refuseAccuracy * 100, avgLatency);

        // 默认只报告不卡阈值；显式指定 eval.minHitRate 时作为门禁
        double minHitRate = Double.parseDouble(System.getProperty("eval.minHitRate", "0"));
        if (minHitRate > 0) {
            assertThat(hitRate)
                    .as("检索命中率低于门禁 %.2f", minHitRate)
                    .isGreaterThanOrEqualTo(minHitRate);
        }
    }

    /**
     * 命中正确的课程排在第几位；0 表示未命中
     */
    private int rankOf(List<Document> documents, List<Long> expectedCourseIds) {
        Set<Long> expected = new LinkedHashSet<>(expectedCourseIds);
        for (int i = 0; i < documents.size(); i++) {
            Long courseId = Convert.toLong(documents.get(i).getMetadata().get(KnowledgeBaseService.META_COURSE_ID));
            if (courseId != null && expected.contains(courseId)) {
                return i + 1;
            }
        }
        return 0;
    }

    private List<EvalCase> loadCases() throws Exception {
        List<EvalCase> cases = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("eval/golden-set.jsonl").getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JsonNode node = MAPPER.readTree(line);
                List<Long> courseIds = new ArrayList<>();
                node.path("expectedCourseIds").forEach(item -> courseIds.add(item.asLong()));
                cases.add(new EvalCase(
                        node.path("id").asText(),
                        node.path("type").asText(),
                        node.path("question").asText(),
                        courseIds,
                        node.path("note").asText("")));
            }
        }
        return cases;
    }

    private String failureRow(EvalCase evalCase, List<Document> documents,
                              boolean refused, long latencyMs, String reason) {
        List<Long> actual = documents.stream()
                .map(doc -> Convert.toLong(doc.getMetadata().get(KnowledgeBaseService.META_COURSE_ID)))
                .distinct()
                .toList();
        return String.format("| %s | %s | %s | %s | %s | %s | %d |",
                evalCase.id(), evalCase.question(),
                evalCase.expectedCourseIds().isEmpty() ? "-" : evalCase.expectedCourseIds(),
                actual, refused ? "是" : "否", reason, latencyMs);
    }

    private void writeReport(List<EvalCase> cases, int answerable, int negative,
                             double hitRate, double mrr, double falseRefusalRate,
                             double refuseAccuracy, long avgLatency,
                             List<String> failures) throws Exception {
        StringBuilder report = new StringBuilder();
        report.append("# RAG 评测报告\n\n");
        report.append("- 语料文档数：").append(this.knowledgeBaseService.docCount()).append('\n');
        report.append("- 用例数：").append(cases.size())
                .append("（可答 ").append(answerable)
                .append(" / 应拒答 ").append(negative).append("）\n");
        report.append("- Top-K：").append(this.aiProperties.getRag().getTopK())
                .append("，相似度阈值：").append(this.aiProperties.getRag().getSimilarityThreshold())
                .append('\n');
        report.append("- 模型：").append(this.aiProperties.getProvider()).append("\n\n");

        report.append("## 指标\n\n");
        report.append("| 指标 | 数值 | 说明 |\n|---|---|---|\n");
        report.append(String.format("| 命中率 hit@K | %.2f%% | 可答问题中，Top-K 命中了正确课程 |%n", hitRate * 100));
        report.append(String.format("| MRR | %.3f | 正确课程排名的倒数均值，越接近 1 越好 |%n", mrr));
        report.append(String.format("| 误拒率 | %.2f%% | 本可回答却被拒答 |%n", falseRefusalRate * 100));
        report.append(String.format("| 拒答准确率 | %.2f%% | 应拒答问题被正确拒答 |%n", refuseAccuracy * 100));
        report.append(String.format("| 平均检索耗时 | %dms | 单次 search 的平均耗时 |%n%n", avgLatency));

        report.append("## 失败明细\n\n");
        if (failures.isEmpty()) {
            report.append("无\n");
        } else {
            report.append("| ID | 问题 | 期望课程 | 实际召回课程 | 是否拒答 | 原因 | 耗时 |\n");
            report.append("|---|---|---|---|---|---|---|\n");
            failures.forEach(row -> report.append(row).append('\n'));
        }

        Path path = Paths.get("target", "rag-eval-report.md");
        Files.createDirectories(path.getParent());
        Files.writeString(path, report.toString(), StandardCharsets.UTF_8);
        System.out.println("[RAG-EVAL] 报告已写入: " + path.toAbsolutePath());
    }

    private record EvalCase(String id, String type, String question,
                            List<Long> expectedCourseIds, String note) {

        boolean answerable() {
            return "answerable".equals(this.type);
        }
    }
}
