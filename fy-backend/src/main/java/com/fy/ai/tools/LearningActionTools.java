package com.fy.ai.tools;

import com.fy.ai.annotation.AgentTool;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.enums.IdemScope;
import com.fy.learning.service.LearningPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 学习计划工具：只挂给学习答疑智能体
 *
 * 制定计划是写操作，必须确认后执行；业务级幂等保证跨会话重复提交也只建一份计划。
 */
@Component
@RequiredArgsConstructor
public class LearningActionTools {

    private final LearningPlanService learningPlanService;

    @AgentTool(readOnly = false, idempotent = true, idemScope = IdemScope.BUSINESS, requireConfirm = true,
            requiredRoles = {2, 3}, confirmText = "确认生成该学习计划？")
    @Tool(description = Constant.Tools.CREATE_LEARNING_PLAN)
    public Map<String, Object> createLearningPlan(
            @ToolParam(description = Constant.ToolParams.COURSE_ID) Long courseId,
            @ToolParam(description = Constant.ToolParams.PLAN_DAYS, required = false) Integer days,
            @ToolParam(description = Constant.ToolParams.DAILY_MINUTES, required = false) Integer dailyMinutes,
            @ToolParam(description = Constant.ToolParams.START_DATE, required = false) String startDate,
            ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        return this.learningPlanService.create(context.safeUserId(), courseId, days, dailyMinutes, startDate);
    }

    @AgentTool(readOnly = true, requiredRoles = {2, 3})
    @Tool(description = Constant.Tools.GET_MY_LEARNING_PLAN)
    public Map<String, Object> getMyLearningPlan(
            @ToolParam(description = Constant.ToolParams.COURSE_ID, required = false) Long courseId,
            ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        return this.learningPlanService.current(context.safeUserId(), courseId);
    }
}
