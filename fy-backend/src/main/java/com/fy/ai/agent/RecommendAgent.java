package com.fy.ai.agent;

import com.fy.ai.enums.AgentTypeEnum;
import com.fy.ai.tool.AgentToolRegistrar;
import com.fy.ai.tools.CourseActionTools;
import com.fy.ai.tools.CourseTools;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 智能导购·推荐智能体：根据用户需求推荐课程（阶段 1 暂不接 RAG，用工具查课程详情）
 */
@Component
public class RecommendAgent extends AbstractAgent {

    private final ToolCallback[] toolCallbacks;

    @Value("${fy.ai.prompt.recommend-agent:}")
    private String systemMessage;

    public RecommendAgent(CourseTools courseTools,
                          CourseActionTools actionTools,
                          AgentToolRegistrar toolRegistrar) {
        // 只读工具与写操作工具分开注册，写操作统一走确认 + 幂等
        ToolCallback[] reads = toolRegistrar.register(courseTools);
        ToolCallback[] writes = toolRegistrar.register(actionTools);
        this.toolCallbacks = new ToolCallback[reads.length + writes.length];
        System.arraycopy(reads, 0, this.toolCallbacks, 0, reads.length);
        System.arraycopy(writes, 0, this.toolCallbacks, reads.length, writes.length);
    }

    @Override
    public AgentTypeEnum getAgentType() {
        return AgentTypeEnum.RECOMMEND;
    }

    @Override
    public String systemMessage() {
        return systemMessage;
    }

    @Override
    public ToolCallback[] toolCallbacks() {
        return this.toolCallbacks;
    }
}
