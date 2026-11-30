package com.fy.ai.config;

import com.fy.ai.memory.RedisChatMemoryRepository;
import cn.hutool.core.util.StrUtil;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.lang.Nullable;

/**
 * Spring AI 配置：业务 ChatClient（带记忆） + 路由 ChatClient（无记忆）
 */
@Configuration
public class SpringAIConfig {

    /**
     * 业务对话用：带多轮记忆
     */
    @Bean
    @Primary
    public ChatClient chatClient(@Qualifier("dashscopeChatModel") @Nullable ChatModel dashScopeChatModel,
                                 @Qualifier("openAiChatModel") @Nullable ChatModel openAiChatModel,
                                 @Qualifier("dashscopeCompatibleChatModel") @Nullable ChatModel compatibleChatModel,
                                 @Value("${fy.ai.provider:dashscope}") String provider,
                                 @Value("${fy.ai.log-prompt:false}") boolean logPrompt,
                                 Advisor loggerAdvisor,
                                 Advisor messageChatMemoryAdvisor) {
        ChatClient.Builder builder = ChatClient.builder(
                this.resolveModel(dashScopeChatModel, openAiChatModel, compatibleChatModel, provider));
        // 完整 prompt/回答属于用户隐私，默认不落日志，排查时再显式打开
        if (logPrompt) {
            builder.defaultAdvisors(loggerAdvisor);
        }
        return builder.defaultAdvisors(messageChatMemoryAdvisor).build();
    }

    /**
     * 意图识别专用：只挂日志，不挂记忆
     * 路由结果不应该出现在用户的历史对话里，从源头上避免污染，
     * 也就不再需要 RecordOptimizationAdvisor 事后 rightPop 打补丁
     */
    @Bean("routingChatClient")
    public ChatClient routingChatClient(@Qualifier("dashscopeChatModel") @Nullable ChatModel dashScopeChatModel,
                                        @Qualifier("openAiChatModel") @Nullable ChatModel openAiChatModel,
                                        @Qualifier("dashscopeCompatibleChatModel") @Nullable ChatModel compatibleChatModel,
                                        @Value("${fy.ai.provider:dashscope}") String provider,
                                        @Value("${fy.ai.log-prompt:false}") boolean logPrompt,
                                        Advisor loggerAdvisor) {
        ChatClient.Builder builder = ChatClient.builder(
                this.resolveModel(dashScopeChatModel, openAiChatModel, compatibleChatModel, provider));
        if (logPrompt) {
            builder.defaultAdvisors(loggerAdvisor);
        }
        return builder.build();
    }

    /**
     * 百炼 OpenAI 兼容模式：qwen4-max / qwen3.7-plus 等新模型只在兼容入口提供，
     * 原生 text-generation 接口会直接返回 InvalidParameter(url error)
     */
    @Bean("dashscopeCompatibleChatModel")
    public ChatModel dashscopeCompatibleChatModel(
            @Value("${spring.ai.dashscope.api-key:}") String apiKey,
            AIProperties aiProperties) {
        var api = OpenAiApi.builder()
                .baseUrl(aiProperties.getCompatibleBaseUrl())
                // 无 Key 时也要能启动，真正的鉴权错误留到调用时暴露
                .apiKey(StrUtil.blankToDefault(apiKey, "missing"))
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(OpenAiChatOptions.builder().model("qwen-plus").build())
                .build();
    }

    private ChatModel resolveModel(@Nullable ChatModel dashScopeChatModel,
                                   @Nullable ChatModel openAiChatModel,
                                   @Nullable ChatModel compatibleChatModel,
                                   String provider) {
        ChatModel model;
        if ("openai".equalsIgnoreCase(provider)) {
            model = openAiChatModel;
        } else if ("dashscope-compatible".equalsIgnoreCase(provider)) {
            model = compatibleChatModel;
        } else {
            model = dashScopeChatModel;
        }
        if (model == null) {
            throw new IllegalStateException("未配置大模型 api-key，请设置环境变量 "
                    + ("openai".equalsIgnoreCase(provider) ? "OPENAI_API_KEY" : "DASHSCOPE_API_KEY"));
        }
        return model;
    }

    @Bean
    public Advisor loggerAdvisor() {
        return new SimpleLoggerAdvisor();
    }

    @Bean
    @ConditionalOnProperty(prefix = "fy.ai.memory", value = "type", havingValue = "Redis", matchIfMissing = true)
    public RedisChatMemoryRepository redisChatMemoryRepository() {
        return new RedisChatMemoryRepository();
    }

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository, AIProperties aiProperties) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(aiProperties.getMemory().getMax())
                .build();
    }

    @Bean
    public Advisor messageChatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(chatMemory).build();
    }
}
