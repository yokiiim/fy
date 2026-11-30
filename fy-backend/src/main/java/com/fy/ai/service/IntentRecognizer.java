package com.fy.ai.service;

import cn.hutool.core.util.StrUtil;
import com.fy.ai.config.AIProperties;
import com.fy.ai.config.ModelCandidates;
import com.fy.ai.context.ChatContext;
import com.fy.ai.context.ChatIntent;
import com.fy.ai.enums.AgentTypeEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 意图识别：一次结构化输出完成「路由 + 槽位解析」
 *
 * 使用独立的 ChatClient（只挂日志 Advisor，不挂记忆 Advisor），
 * 避免路由过程污染用户的会话历史；模型按候选链优先使用免费模型。
 *
 * 路由本身也是一次 LLM 调用，必须单独落一行 trace：
 * 否则首字延迟与 token 成本都会被低估。
 */
@Slf4j
@Service
public class IntentRecognizer {

    private final ChatClient routingChatClient;
    private final ModelCandidates modelCandidates;
    private final AiTraceService aiTraceService;
    private final AIProperties aiProperties;
    private final BudgetService budgetService;
    private final String systemPrompt;

    public IntentRecognizer(@Qualifier("routingChatClient") ChatClient routingChatClient,
                            ModelCandidates modelCandidates,
                            AiTraceService aiTraceService,
                            AIProperties aiProperties,
                            BudgetService budgetService,
                            @Value("${fy.ai.prompt.intent-recognizer:}") String systemPrompt) {
        this.routingChatClient = routingChatClient;
        this.modelCandidates = modelCandidates;
        this.aiTraceService = aiTraceService;
        this.aiProperties = aiProperties;
        this.budgetService = budgetService;
        this.systemPrompt = systemPrompt;
    }

    public ChatIntent recognize(String question, ChatContext context) {
        long start = System.currentTimeMillis();
        List<String> models = this.modelCandidates.chatModels();
        List<String> attempts = models.isEmpty() ? List.of("") : models;
        for (String model : attempts) {
            try {
                var spec = this.routingChatClient.prompt();
                if (StrUtil.isNotBlank(model)) {
                    spec = spec.options(this.modelCandidates.optionsOf(model));
                }
                var response = spec.system(this.systemPrompt)
                        .user(question)
                        .call()
                        .responseEntity(ChatIntent.class);
                ChatIntent intent = response.getEntity();

                if (intent != null && AgentTypeEnum.agentNameOf(intent.agent()) != null) {
                    long cost = System.currentTimeMillis() - start;
                    this.recordTrace(context, model, response.getResponse(), cost, "SUCCESS", null);
                    log.info("[intent] model={}, agent={}, slots={}, cost={}ms",
                            StrUtil.blankToDefault(model, "默认"), intent.agent(), intent.slots(), cost);
                    return intent;
                }
                log.warn("[intent] model={} 返回无法识别的结果: {}",
                        StrUtil.blankToDefault(model, "默认"), intent);
            } catch (Exception e) {
                log.warn("[intent] model={} 识别失败: {}",
                        StrUtil.blankToDefault(model, "默认"), e.getMessage());
            }
        }
        long cost = System.currentTimeMillis() - start;
        this.recordTrace(context, null, null, cost, "FAILED", "所有候选模型均失败");
        log.warn("[intent] 所有候选模型均失败，回落 RECOMMEND, cost={}ms", cost);
        return ChatIntent.fallback();
    }

    /**
     * 路由 trace：agentType 固定 ROUTER，便于与业务回答分开统计
     */
    private void recordTrace(ChatContext context,
                             String model,
                             ChatResponse response,
                             long costMs,
                             String status,
                             String errorMsg) {
        try {
            Usage usage = response == null || response.getMetadata() == null
                    ? null : response.getMetadata().getUsage();
            this.aiTraceService.record(context,
                    "ROUTER",
                    StrUtil.blankToDefault(model, this.aiProperties.getProvider()),
                    usage == null ? null : usage.getPromptTokens(),
                    usage == null ? null : usage.getCompletionTokens(),
                    costMs,
                    status,
                    errorMsg);
            // 路由也是真实消耗，按实际 usage 计入当日预算
            if (usage != null) {
                this.budgetService.consume(context.safeUserId(),
                        usage.getPromptTokens(), usage.getCompletionTokens());
            }
        } catch (Exception e) {
            log.warn("[intent] trace 记录失败: {}", e.getMessage());
        }
    }
}
