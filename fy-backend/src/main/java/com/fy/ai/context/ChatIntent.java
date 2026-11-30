package com.fy.ai.context;

import java.util.Map;

/**
 * 结构化意图：一次模型调用同时得到「路由目标 + 槽位 + 理由」
 *
 * 相比原来只返回一个智能体名的 RouteAgent：
 * 1. 少一次 LLM 往返，首字延迟减半
 * 2. 不写会话记忆，不需要 RecordOptimizationAdvisor 事后清理
 * 3. 槽位可以透传给工具，减少模型二次推断
 */
public record ChatIntent(String agent, Map<String, Object> slots, String reason) {

    public static ChatIntent fallback() {
        return new ChatIntent("RECOMMEND", Map.of(), "识别失败，回落推荐");
    }
}
