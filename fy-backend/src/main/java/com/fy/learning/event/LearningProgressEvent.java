package com.fy.learning.event;

/**
 * 学习进度事件：小节学完后由学习服务发布，学习计划监听后推进 cursor_day
 *
 * 用事件解耦而不是直接注入：LearningPlanService 依赖 LearningService（校验已购），
 * 反向直接依赖会形成循环。
 */
public record LearningProgressEvent(Long userId, Long courseId, Long sectionId, boolean finished) {
}
