package com.fy.ai.agent;

import com.fy.ai.context.ChatContext;
import com.fy.ai.enums.AgentTypeEnum;
import com.fy.ai.vo.ChatEventVO;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * AI 代理接口，定义处理聊天事件和会话的核心能力
 */
public interface Agent {

    ToolCallback[] EMPTY_TOOL_CALLBACKS = new ToolCallback[0];

    Flux<ChatEventVO> processStream(String question, ChatContext context);

    String process(String question, ChatContext context);

    AgentTypeEnum getAgentType();

    void stop(ChatContext context);

    default String systemMessage() {
        return "";
    }

    /**
     * 返回受治理的工具回调（由 AgentToolRegistrar 包装）
     */
    default ToolCallback[] toolCallbacks() {
        return EMPTY_TOOL_CALLBACKS;
    }

    /**
     * 子类补充的额外工具上下文，身份字段由 AbstractAgent 统一注入
     */
    default Map<String, Object> toolContext(ChatContext context) {
        return Map.of();
    }

    default List<Advisor> advisors() {
        return List.of();
    }

    default Map<String, Object> advisorParams(ChatContext context) {
        return Map.of();
    }

    default Map<String, Object> systemMessageParams() {
        return Map.of();
    }
}
