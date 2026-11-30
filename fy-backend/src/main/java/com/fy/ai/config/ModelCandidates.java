package com.fy.ai.config;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型候选链：按配置顺序优先使用免费模型，失败再切下一个（最后一个通常是付费模型）
 *
 * 只有 dashscope 走多模型链；openai 分支沿用 Spring AI 的默认单模型配置。
 */
@Component
@RequiredArgsConstructor
public class ModelCandidates {

    private final AIProperties aiProperties;

    public List<String> chatModels() {
        String provider = this.aiProperties.getProvider();
        if (!"dashscope".equalsIgnoreCase(provider) && !"dashscope-compatible".equalsIgnoreCase(provider)) {
            return List.of();
        }
        List<String> models = this.aiProperties.getChatModels();
        if (models == null || models.isEmpty()) {
            return List.of();
        }
        List<String> result = new ArrayList<>(models.size());
        for (String model : models) {
            if (model != null && !model.isBlank()) {
                result.add(model.trim());
            }
        }
        return result;
    }

    /**
     * 构造当前 provider 对应的、只覆盖 model 的请求参数
     */
    public ChatOptions optionsOf(String model) {
        int maxTokens = this.aiProperties.getBudget().getMaxCompletionTokens();
        if ("dashscope".equalsIgnoreCase(this.aiProperties.getProvider())) {
            var builder = com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions.builder()
                    .withModel(model);
            if (maxTokens > 0) {
                builder.withMaxToken(maxTokens);
            }
            return builder.build();
        }
        // openai 与 dashscope-compatible 都走 OpenAI 协议
        var builder = org.springframework.ai.openai.OpenAiChatOptions.builder().model(model);
        if (maxTokens > 0) {
            builder.maxTokens(maxTokens);
        }
        return builder.build();
    }
}
