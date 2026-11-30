package com.fy.ai.rag;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import org.springframework.ai.document.Document;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 引用白名单校验
 *
 * 模型被要求用【课程名 / 章节 / 小节】标注来源，但提示词不能保证它只引用召回片段。
 * 这里在回答结束后做一次确定性校验：
 * 1. 只把「包含分隔符的方括号内容」当引用，避免把【重点】这类强调语误判
 * 2. 允许模型省略中间层级（引用「课程 / 小节」也能匹配到「课程 / 章节 / 小节」）
 * 3. 任何召回片段中不存在的引用，都视为编造，调用方据此丢弃来源卡片并标记 UNGROUNDED
 */
public final class CitationGuard {

    private static final Pattern CITATION = Pattern.compile("【([^】]{1,120})】");
    private static final Pattern SEPARATOR = Pattern.compile("\\s*[/／·・|｜]\\s*");

    private CitationGuard() {
    }

    /**
     * 返回回答中无法在召回片段里找到出处的引用原文
     */
    public static List<String> unknownCitations(String answer, List<Document> hits) {
        if (StrUtil.isBlank(answer)) {
            return List.of();
        }
        Set<Set<String>> allowed = new LinkedHashSet<>();
        if (hits != null) {
            for (Document hit : hits) {
                List<String> segments = segments(Convert.toStr(
                        hit.getMetadata().get(KnowledgeBaseService.META_TITLE), ""));
                if (!segments.isEmpty()) {
                    allowed.add(new LinkedHashSet<>(segments));
                }
            }
        }

        List<String> unknown = new ArrayList<>();
        Matcher matcher = CITATION.matcher(answer);
        while (matcher.find()) {
            String cited = matcher.group(1).trim();
            List<String> segments = segments(cited);
            // 单段方括号更像强调语，不参与引用校验
            if (segments.size() < 2) {
                continue;
            }
            boolean matched = allowed.stream().anyMatch(known -> known.containsAll(segments));
            if (!matched) {
                unknown.add(cited);
            }
        }
        return unknown;
    }

    private static List<String> segments(String title) {
        if (StrUtil.isBlank(title)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String part : SEPARATOR.split(title.trim())) {
            String segment = part.trim();
            if (!segment.isEmpty()) {
                result.add(segment);
            }
        }
        return result;
    }
}
