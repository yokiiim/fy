package com.fy.ai.rag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 引用白名单：只允许回答引用召回片段中真实存在的标题
 */
class CitationGuardTest {

    private final List<Document> hits = List.of(
            new Document("正文", Map.of(
                    KnowledgeBaseService.META_TITLE, "Redis 分布式锁 / 第1章 / 1.1 Redisson")));

    @Test
    @DisplayName("与召回标题完全一致时通过")
    void 精确标题通过() {
        String answer = "Redisson 通过看门狗续期。【Redis 分布式锁 / 第1章 / 1.1 Redisson】";

        assertThat(CitationGuard.unknownCitations(answer, this.hits)).isEmpty();
    }

    @Test
    @DisplayName("模型省略章节层级时仍然通过")
    void 省略章节通过() {
        String answer = "锁续期依赖看门狗。【Redis 分布式锁 / 1.1 Redisson】";

        assertThat(CitationGuard.unknownCitations(answer, this.hits)).isEmpty();
    }

    @Test
    @DisplayName("使用中点分隔也能匹配")
    void 中点分隔通过() {
        String answer = "看门狗机制。【Redis 分布式锁·1.1 Redisson】";

        assertThat(CitationGuard.unknownCitations(answer, this.hits)).isEmpty();
    }

    @Test
    @DisplayName("召回片段中不存在的标题被识别为编造")
    void 编造标题被识别() {
        String answer = "参考【Redis 分布式锁 / 第9章 / 9.9 高并发】";

        assertThat(CitationGuard.unknownCitations(answer, this.hits))
                .containsExactly("Redis 分布式锁 / 第9章 / 9.9 高并发");
    }

    @Test
    @DisplayName("单段方括号按强调语处理，不参与引用校验")
    void 强调语忽略() {
        String answer = "【重点】看门狗续期不能省。";

        assertThat(CitationGuard.unknownCitations(answer, this.hits)).isEmpty();
    }

    @Test
    @DisplayName("没有任何召回片段时，多段引用视为未知")
    void 无召回时引用未知() {
        assertThat(CitationGuard.unknownCitations("参考【课程A / 小节B】", List.of()))
                .hasSize(1);
    }
}
