package com.fy.ai.tool;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * 带守卫的工具回调：把工具定义原样暴露给模型，执行时统一走 ToolExecutionGuard
 */
public class GuardedToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final ToolPolicy policy;
    private final ToolExecutionGuard guard;

    public GuardedToolCallback(ToolCallback delegate, ToolPolicy policy, ToolExecutionGuard guard) {
        this.delegate = delegate;
        this.policy = policy;
        this.guard = guard;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return this.delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return this.delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return this.call(toolInput, new ToolContext(java.util.Map.of()));
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return this.guard.execute(this.policy, this.delegate, toolInput, toolContext);
    }
}
