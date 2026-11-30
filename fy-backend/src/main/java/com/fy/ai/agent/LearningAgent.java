package com.fy.ai.agent;

import cn.hutool.core.util.StrUtil;
import com.fy.ai.config.AIProperties;
import com.fy.ai.config.ToolResultHolder;
import com.fy.ai.context.ChatContext;
import com.fy.ai.enums.AgentTypeEnum;
import com.fy.ai.enums.ChatEventTypeEnum;
import com.fy.ai.rag.CitationGuard;
import com.fy.ai.rag.KnowledgeBaseService;
import com.fy.ai.service.AiPersistence;
import com.fy.ai.service.AiSessionService;
import com.fy.ai.service.AiTraceService;
import com.fy.ai.tool.AgentToolRegistrar;
import com.fy.ai.tools.CourseTools;
import com.fy.ai.tools.LearningActionTools;
import com.fy.ai.vo.ChatEventVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * 学习答疑智能体：
 * 1. 知识型问题走 RAG：检索课程知识库，命中后把资料注入系统提示词并要求带引用
 * 2. 检索无命中且不是「我的学习数据」类问题，直接拒答，不调用模型，避免幻觉
 * 3. 个人学习数据类问题（我的课程/进度）交给工具查询，身份由 ToolContext 注入
 */
@Slf4j
@Component
public class LearningAgent extends AbstractAgent {

    /** 未命中时的固定拒答话术：不交给模型自由发挥 */
    public static final String REFUSAL_TEXT = "抱歉，课程资料里没有找到相关内容。您可以换个说法，或联系讲师进一步确认。";

    /** 个人学习数据类问题的关键词：这类问题允许跳过 RAG，直接走工具 */
    private static final List<String> PERSONAL_KEYWORDS =

            List.of("我的课程", "我报名", "已报名", "我的进度", "学习进度", "我学过", "学了",
                    "学习计划", "制定计划", "安排学习", "几天学完", "学完课程",
                    "今天学什么", "从哪继续", "接着学", "继续学习", "下一步学");

    /** 模型自认「资料不足」的遁词：出现这些说明回答没有落地，不能推送引用 */
    private static final List<String> HEDGE_PHRASES =
            List.of("资料里没有", "资料中没有", "资料未包含", "没有找到相关", "无法为你解答", "无法回答");

    /** 请求级标记：回答里出现白名单外引用时写入，doFinally 据此把 trace 标成 UNGROUNDED */
    private static final String UNGROUNDED_FLAG = "ragUngrounded";

    private final ToolCallback[] toolCallbacks;
    private final KnowledgeBaseService knowledgeBaseService;
    private final AiPersistence aiPersistence;
    private final AiTraceService aiTraceService;
    private final AiSessionService aiSessionService;
    private final AIProperties aiProperties;

    @Value("${fy.ai.prompt.learning-agent:}")
    private String systemMessage;

    public LearningAgent(CourseTools courseTools,
                         LearningActionTools actionTools,
                         AgentToolRegistrar toolRegistrar,
                         KnowledgeBaseService knowledgeBaseService,
                         AiPersistence aiPersistence,
                         AiTraceService aiTraceService,
                         AiSessionService aiSessionService,
                         AIProperties aiProperties) {
        // 只读工具与写操作工具分开注册：制定计划属于写操作，统一走确认 + 幂等
        ToolCallback[] reads = toolRegistrar.register(courseTools);
        ToolCallback[] writes = toolRegistrar.register(actionTools);
        this.toolCallbacks = new ToolCallback[reads.length + writes.length];
        System.arraycopy(reads, 0, this.toolCallbacks, 0, reads.length);
        System.arraycopy(writes, 0, this.toolCallbacks, reads.length, writes.length);
        this.knowledgeBaseService = knowledgeBaseService;
        this.aiPersistence = aiPersistence;
        this.aiTraceService = aiTraceService;
        this.aiSessionService = aiSessionService;
        this.aiProperties = aiProperties;
    }

    @Override
    public AgentTypeEnum getAgentType() {
        return AgentTypeEnum.LEARNING;
    }

    @Override
    public String systemMessage() {
        return systemMessage;
    }

    @Override
    public ToolCallback[] toolCallbacks() {
        return this.toolCallbacks;
    }

    @Override
    public Flux<ChatEventVO> processStream(String question, ChatContext context) {
        // 个人学习数据类问题不走向量检索：课程文档与「我报名了什么」无关，
        // 硬塞检索结果只会让模型给出无意义的引用
        boolean personal = this.isPersonalQuestion(question);
        List<Document> hits = personal ? List.of() : this.knowledgeBaseService.search(question);
        if (hits.isEmpty() && !personal) {
            return this.refuse(context, "知识库无命中");
        }
        if (!hits.isEmpty()) {
            // L1：问题里的英文术语必须能在召回片段中找到，否则是「知识库没有这个话题」
            List<String> missing = this.knowledgeBaseService.uncoveredTerms(question, hits);
            if (!missing.isEmpty()) {
                log.info("[rag] 术语未被资料覆盖，直接拒答: question={}, missing={}", question, missing);
                return this.refuse(context, "术语未覆盖: " + String.join(",", missing));
            }
            // 引用信息随 PARAM 事件下发，前端据此展示来源卡片
            ToolResultHolder.put(context.requestId(), "ragCitations",
                    this.knowledgeBaseService.citations(hits));
        }
        String refContext = personal
                ? "（该问题涉及用户自己的学习数据，请调用工具查询，不要编造）"
                : this.knowledgeBaseService.formatContext(hits);

        String requestId = context.requestId();
        StringBuilder answer = new StringBuilder();
        return super.processStream(question, Map.of("context", refContext), context)
                .doOnNext(event -> {
                    if (event.getEventType() == ChatEventTypeEnum.DATA.getValue()
                            && event.getEventData() instanceof String text) {
                        answer.append(text);
                    }
                })
                // L5：回答未落地或引用了白名单外的标题时，来源卡片会误导用户，必须移除
                .filter(event -> this.keepEvent(event, answer.toString(), requestId, hits));
    }

    @SuppressWarnings("unchecked")
    private boolean keepEvent(ChatEventVO event, String answer, String requestId, List<Document> hits) {
        if (event.getEventType() != ChatEventTypeEnum.PARAM.getValue()) {
            return true;
        }
        boolean hedge = this.isUngrounded(answer);
        List<String> unknown = CitationGuard.unknownCitations(answer, hits);
        if (!hedge && unknown.isEmpty()) {
            return true;
        }
        // PARAM 事件里同时可能有课程/进度卡片，只移除引用字段，保留其余卡片
        Map<String, Object> payload = event.getEventData() instanceof Map<?, ?> map
                ? (Map<String, Object>) map : null;
        if (payload != null) {
            payload.remove("ragCitations");
        }
        // doFinally 在 PARAM 过滤之后执行，用请求级标记把 trace 修正为 UNGROUNDED
        ToolResultHolder.put(requestId, UNGROUNDED_FLAG, Boolean.TRUE);
        log.info("[rag] 回答引用不可信，已移除来源卡片: requestId={}, hedge={}, unknown={}",
                requestId, hedge, unknown);
        return payload != null && !payload.isEmpty();
    }

    @Override
    protected String finalStatus(String status, String answer, ChatContext context) {
        if ("SUCCESS".equals(status)
                && (this.isUngrounded(answer)
                || Boolean.TRUE.equals(ToolResultHolder.get(context.requestId(), UNGROUNDED_FLAG)))) {
            return "UNGROUNDED";
        }
        return status;
    }

    private boolean isUngrounded(String answer) {
        if (StrUtil.isBlank(answer)) {
            return false;
        }
        return HEDGE_PHRASES.stream().anyMatch(answer::contains);
    }

    /**
     * 无命中直接拒答：不产生模型费用，也不会编造引用
     */
    private Flux<ChatEventVO> refuse(ChatContext context, String reason) {
        long latency = 0L;
        String model = this.aiProperties.getProvider();
        this.aiPersistence.async("refusal-trace", () -> this.aiTraceService.record(context,
                this.getAgentType().name(), model, null, null, latency, "REFUSED", reason));
        this.aiPersistence.async("refusal-message", () -> this.aiSessionService.recordAssistantAnswer(
                context, this.getAgentType().name(), model, REFUSAL_TEXT));
        return Flux.just(
                ChatEventVO.builder()
                        .eventData(REFUSAL_TEXT)
                        .eventType(ChatEventTypeEnum.DATA.getValue())
                        .build(),
                // 拒答时给出转人工入口，前端据此展示「转人工」按钮
                ChatEventVO.builder()
                        .eventData("{\"transferable\":true}")
                        .eventType(ChatEventTypeEnum.TRANSFER.getValue())
                        .build(),
                STOP_EVENT);
    }

    private boolean isPersonalQuestion(String question) {
        if (StrUtil.isBlank(question)) {
            return false;
        }
        return PERSONAL_KEYWORDS.stream().anyMatch(question::contains);
    }
}
