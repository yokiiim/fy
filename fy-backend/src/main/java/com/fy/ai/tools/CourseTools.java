package com.fy.ai.tools;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import com.fy.ai.annotation.AgentTool;
import com.fy.ai.config.ToolResultHolder;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.tools.result.CourseInfo;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.service.CourseService;
import com.fy.learning.service.LearningService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 课程相关工具：供智能体调用查询课程详情
 *
 * 标注 @AgentTool 后由 AgentToolRegistrar 包装，执行时统一做身份注入与角色校验
 */
@Component
@RequiredArgsConstructor
public class CourseTools {

    private final CourseService courseService;
    private final LearningService learningService;

    private static final String FIELD_NAME_FORMAT = "{}_{}";

    @AgentTool(readOnly = true)
    @Tool(description = Constant.Tools.QUERY_COURSE_BY_ID)
    public CourseInfo queryCourseById(@ToolParam(description = Constant.ToolParams.COURSE_ID) Long courseId,
                                      ToolContext toolContext) {
        Course course;
        try {
            course = courseService.getById(courseId);
        } catch (BizException e) {
            // 课程不存在，返回 null 交给模型处理
            return null;
        }
        if (course == null) {
            return null;
        }

        var courseInfo = CourseInfo.of(course);
        var requestId = MapUtil.getStr(toolContext.getContext(), Constant.REQUEST_ID);
        var field = StrUtil.format(FIELD_NAME_FORMAT, StrUtil.lowerFirst(CourseInfo.class.getSimpleName()), courseId);
        ToolResultHolder.put(requestId, field, courseInfo);
        return courseInfo;
    }

    /**
     * 查询「我的课程」：用于验证身份确实通过 ToolContext 传到了工具执行线程
     */
    @AgentTool(readOnly = true, requiredRoles = {2, 3})
    @Tool(description = Constant.Tools.QUERY_MY_COURSES)
    public List<Map<String, Object>> queryMyCourses(ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        if (!context.isLogin()) {
            return List.of();
        }
        return learningService.myCourses(context.safeUserId());
    }
}
