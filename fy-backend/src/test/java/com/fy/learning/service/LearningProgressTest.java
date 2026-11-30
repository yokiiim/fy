package com.fy.learning.service;

import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.mapper.CourseCatalogueMapper;
import com.fy.course.mapper.CourseMapper;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.entity.LearningRecord;
import com.fy.learning.mapper.LearningLessonMapper;
import com.fy.learning.mapper.LearningRecordMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 学习进度上报规则单元测试：
 * 1. 未购买课程直接拒绝
 * 2. 已完成的小节不可回退为未完成
 * 3. 播放位置只增不减
 * 4. 负数播放位置归零
 * 5. 首次完成写入完成时间并同步课表
 */
@ExtendWith(MockitoExtension.class)
class LearningProgressTest {

    private static final Long USER_ID = 7L;
    private static final Long COURSE_ID = 1L;
    private static final Long SECTION_ID = 100L;

    @Mock
    private LearningLessonMapper lessonMapper;

    @Mock
    private LearningRecordMapper recordMapper;

    @Mock
    private CourseCatalogueMapper catalogueMapper;

    @Mock
    private CourseMapper courseMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private LearningService learningService;

    @Test
    @DisplayName("未购买课程上报进度直接拒绝")
    void 未购买课程上报被拒绝() {
        // 课表里没有这一节，且课程是付费课程，课表里也没有该课程任何记录
        when(this.lessonMapper.selectCount(any())).thenReturn(0L);
        Course course = new Course();
        course.setId(COURSE_ID);
        course.setIsFree(0);
        when(this.courseMapper.selectById(COURSE_ID)).thenReturn(course);

        assertThatThrownBy(() -> this.learningService.recordProgress(
                USER_ID, COURSE_ID, SECTION_ID, 10, false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("尚未购买");

        verify(this.recordMapper, never()).insert(any(LearningRecord.class));
    }

    @Test
    @DisplayName("已完成的小节重复上报未完成，状态保持已完成")
    void 已完成不可回退() {
        LearningRecord existing = new LearningRecord();
        existing.setId(1L);
        existing.setMoment(30);
        existing.setFinished(1);
        existing.setFinishTime(LocalDateTime.now().minusDays(1));

        when(this.lessonMapper.selectCount(any())).thenReturn(1L);
        when(this.recordMapper.selectOne(any())).thenReturn(existing);

        this.learningService.recordProgress(USER_ID, COURSE_ID, SECTION_ID, 10, false);

        assertThat(existing.getMoment()).isEqualTo(30);
        assertThat(existing.getFinished()).isEqualTo(1);
        assertThat(existing.getFinishTime()).isNotNull();
        verify(this.recordMapper).updateById(existing);
        // 未完成上报不应改动课表
        verify(this.lessonMapper, never()).updateById(any(LearningLesson.class));
    }

    @Test
    @DisplayName("播放位置倒退时取历史最大值")
    void 播放位置只增不减() {
        LearningRecord existing = new LearningRecord();
        existing.setId(1L);
        existing.setMoment(30);
        existing.setFinished(0);

        when(this.lessonMapper.selectCount(any())).thenReturn(1L);
        when(this.recordMapper.selectOne(any())).thenReturn(existing);

        // 用户拖回 10 秒重新播放
        this.learningService.recordProgress(USER_ID, COURSE_ID, SECTION_ID, 10, false);

        assertThat(existing.getMoment()).isEqualTo(30);
        verify(this.recordMapper).updateById(existing);
    }

    @Test
    @DisplayName("播放位置前进时更新为更大的值")
    void 播放位置前进时更新() {
        LearningRecord existing = new LearningRecord();
        existing.setId(1L);
        existing.setMoment(30);
        existing.setFinished(0);

        when(this.lessonMapper.selectCount(any())).thenReturn(1L);
        when(this.recordMapper.selectOne(any())).thenReturn(existing);

        this.learningService.recordProgress(USER_ID, COURSE_ID, SECTION_ID, 50, false);

        assertThat(existing.getMoment()).isEqualTo(50);
    }

    @Test
    @DisplayName("负数播放位置归零后入库")
    void 负数播放位置归零() {
        when(this.lessonMapper.selectCount(any())).thenReturn(1L);
        when(this.recordMapper.selectOne(any())).thenReturn(null);

        this.learningService.recordProgress(USER_ID, COURSE_ID, SECTION_ID, -5, false);

        ArgumentCaptor<LearningRecord> captor = ArgumentCaptor.forClass(LearningRecord.class);
        verify(this.recordMapper).insert(captor.capture());
        LearningRecord saved = captor.getValue();
        assertThat(saved.getMoment()).isZero();
        assertThat(saved.getFinished()).isZero();
        assertThat(saved.getFinishTime()).isNull();
    }

    @Test
    @DisplayName("首次完成写入完成时间并同步课表已学标记")
    void 首次完成同步课表() {
        LearningLesson lesson = new LearningLesson();
        lesson.setId(9L);
        lesson.setLearned(0);

        when(this.lessonMapper.selectCount(any())).thenReturn(1L);
        when(this.recordMapper.selectOne(any())).thenReturn(null);
        when(this.lessonMapper.selectOne(any())).thenReturn(lesson);

        this.learningService.recordProgress(USER_ID, COURSE_ID, SECTION_ID, 120, true);

        ArgumentCaptor<LearningRecord> captor = ArgumentCaptor.forClass(LearningRecord.class);
        verify(this.recordMapper).insert(captor.capture());
        LearningRecord saved = captor.getValue();
        assertThat(saved.getMoment()).isEqualTo(120);
        assertThat(saved.getFinished()).isEqualTo(1);
        assertThat(saved.getFinishTime()).isNotNull();

        assertThat(lesson.getLearned()).isEqualTo(1);
        verify(this.lessonMapper).updateById(lesson);
    }
}
