package com.fy.learning.service;

import com.fy.ai.entity.AiLearningPlan;
import com.fy.ai.entity.AiLearningPlanItem;
import com.fy.ai.mapper.AiLearningPlanItemMapper;
import com.fy.ai.mapper.AiLearningPlanMapper;
import com.fy.learning.event.LearningProgressEvent;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 学习计划断点推进测试：
 * 1. 学完一节的当天任务，cursor_day 推到下一个未完成天
 * 2. 全部完成时计划收口为已完成
 * 3. 未完成上报不推进
 * 4. 小节不在计划里时不改计划
 */
class LearningPlanCheckpointTest {

    private AiLearningPlanMapper planMapper;
    private AiLearningPlanItemMapper itemMapper;
    private LearningPlanService service;

    /**
     * 纯单元测试没有经过 Spring 的 Mapper 扫描，LambdaUpdateWrapper.set 需要手动初始化表缓存
     */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AiLearningPlan.class);
        TableInfoHelper.initTableInfo(assistant, AiLearningPlanItem.class);
    }

    @BeforeEach
    void setUp() {
        this.planMapper = mock(AiLearningPlanMapper.class);
        this.itemMapper = mock(AiLearningPlanItemMapper.class);
        // 断点推进不依赖课程与已购校验，后两个依赖传 null 即可
        this.service = new LearningPlanService(this.planMapper, this.itemMapper, null, null, null);
    }

    @Test
    @DisplayName("学完当天任务后 cursor_day 推进到下一天")
    void 完成任务推进cursor() {
        AiLearningPlan plan = this.plan(3);
        when(this.planMapper.selectOne(any())).thenReturn(plan);
        when(this.itemMapper.update(any(), any())).thenReturn(1);
        when(this.itemMapper.selectOne(any())).thenReturn(this.item(2, 0));

        this.service.onProgress(new LearningProgressEvent(7L, 1L, 100L, true));

        assertThat(plan.getCursorDay()).isEqualTo(2);
        assertThat(plan.getStatus()).isEqualTo(1);
        verify(this.planMapper).updateById(plan);
    }

    @Test
    @DisplayName("最后一个小节完成后计划标记为已完成")
    void 全部完成收口计划() {
        AiLearningPlan plan = this.plan(3);
        when(this.planMapper.selectOne(any())).thenReturn(plan);
        when(this.itemMapper.update(any(), any())).thenReturn(1);
        when(this.itemMapper.selectOne(any())).thenReturn(null);

        this.service.onProgress(new LearningProgressEvent(7L, 1L, 300L, true));

        assertThat(plan.getStatus()).isEqualTo(2);
        assertThat(plan.getCursorDay()).isEqualTo(3);
        verify(this.planMapper).updateById(plan);
    }

    @Test
    @DisplayName("未完成上报不触发计划推进")
    void 未完成不推进() {
        this.service.onProgress(new LearningProgressEvent(7L, 1L, 100L, false));

        verifyNoInteractions(this.planMapper, this.itemMapper);
    }

    @Test
    @DisplayName("小节不在计划中时不修改计划")
    void 不在计划中不推进() {
        AiLearningPlan plan = this.plan(3);
        when(this.planMapper.selectOne(any())).thenReturn(plan);
        when(this.itemMapper.update(any(), any())).thenReturn(0);

        this.service.onProgress(new LearningProgressEvent(7L, 1L, 999L, true));

        verify(this.planMapper, never()).updateById(any(AiLearningPlan.class));
        assertThat(plan.getCursorDay()).isEqualTo(1);
    }

    @Test
    @DisplayName("进行中的计划会进入今日待提醒列表")
    void 待提醒计划() {
        AiLearningPlan plan = this.plan(3);
        when(this.planMapper.selectList(any())).thenReturn(java.util.List.of(plan));
        AiLearningPlanItem task = this.item(1, 0);
        task.setSectionName("1-1 目录结构");
        when(this.itemMapper.selectList(any())).thenReturn(java.util.List.of(task));

        var reminders = this.service.pendingToday();

        assertThat(reminders).hasSize(1);
        assertThat(reminders.get(0).userId()).isEqualTo(7L);
        assertThat(reminders.get(0).tasks()).containsExactly("1-1 目录结构");
    }

    private AiLearningPlan plan(int days) {
        AiLearningPlan plan = new AiLearningPlan();
        plan.setId(1L);
        plan.setUserId(7L);
        plan.setCourseId(1L);
        plan.setDays(days);
        plan.setStatus(1);
        plan.setCursorDay(1);
        return plan;
    }

    private AiLearningPlanItem item(int dayIndex, int status) {
        AiLearningPlanItem item = new AiLearningPlanItem();
        item.setDayIndex(dayIndex);
        item.setStatus(status);
        return item;
    }
}
