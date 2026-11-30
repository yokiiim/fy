package com.fy.learning.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseCatalogue;
import com.fy.course.mapper.CourseCatalogueMapper;
import com.fy.course.mapper.CourseMapper;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.entity.LearningRecord;
import com.fy.learning.event.LearningProgressEvent;
import com.fy.learning.mapper.LearningLessonMapper;
import com.fy.learning.mapper.LearningRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习服务：课表查询 + 学习进度上报
 */
@Slf4j
@Service
public class LearningService {

    @Autowired
    private LearningLessonMapper lessonMapper;

    @Autowired
    private LearningRecordMapper recordMapper;

    @Autowired
    private CourseCatalogueMapper catalogueMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    /**
     * 查询我的课表（某课程下所有可学小节）
     */
    public List<LearningLesson> myLessons(Long userId, Long courseId) {
        return lessonMapper.selectList(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .orderByAsc(LearningLesson::getSectionId));
    }

    /**
     * 查询我的已购课程列表（含学习进度统计）
     * 依据 learning_lesson 课表按课程分组，统计已学/总节数
     */
    public List<Map<String, Object>> myCourses(Long userId) {
        List<LearningLesson> lessons = lessonMapper.selectList(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId));
        if (lessons.isEmpty()) {
            return new ArrayList<>();
        }

        // courseId -> [总节数, 已学节数]
        Map<Long, long[]> stat = new LinkedHashMap<>();
        for (LearningLesson lesson : lessons) {
            long[] arr = stat.computeIfAbsent(lesson.getCourseId(), k -> new long[2]);
            arr[0]++;
            if (lesson.getLearned() != null && lesson.getLearned() == 1) {
                arr[1]++;
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        // 课程真实小节数（有目录时以目录为准，课表可能是旧版占位数据）
        Map<Long, Long> sectionCount = new LinkedHashMap<>();
        for (CourseCatalogue section : catalogueMapper.selectList(new LambdaQueryWrapper<CourseCatalogue>()
                .eq(CourseCatalogue::getCataType, 2))) {
            sectionCount.merge(section.getCourseId(), 1L, Long::sum);
        }
        for (Map.Entry<Long, long[]> entry : stat.entrySet()) {
            Long courseId = entry.getKey();
            Course course = courseMapper.selectById(courseId);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("courseId", courseId);
            item.put("courseName", course != null ? course.getName() : "课程 " + courseId);
            item.put("cover", course != null ? course.getCover() : null);
            item.put("learnedCount", entry.getValue()[1]);
            item.put("totalCount", sectionCount.getOrDefault(courseId, entry.getValue()[0]));
            result.add(item);
        }
        return result;
    }

    /**
     * 查询某课程的学习进度
     */
    public List<LearningRecord> progress(Long userId, Long courseId) {
        return recordMapper.selectList(new LambdaQueryWrapper<LearningRecord>()
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getCourseId, courseId)
                .orderByAsc(LearningRecord::getSectionId));
    }

    /**
     * 上报学习进度（断点续播）
     * 同一个小节重复上报时更新进度，而不是插入多条
     */
    public void recordProgress(Long userId, Long courseId, Long sectionId, Integer moment, boolean finished) {
        // 校验学习资格：课表里必须有这一节
        Long lessonCount = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .eq(LearningLesson::getSectionId, sectionId));
        if (lessonCount == null || lessonCount == 0) {
            // 课表里没有这一节：免费课程自动补建课表；已购买付费课程的为新增小节补一条
            Course course = courseMapper.selectById(courseId);
            boolean isFree = course != null && course.getIsFree() != null && course.getIsFree() == 1;
            if (isFree) {
                generateLessons(userId, courseId, course.getSectionNum());
            } else {
                Long owned = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                        .eq(LearningLesson::getUserId, userId)
                        .eq(LearningLesson::getCourseId, courseId));
                if (owned == null || owned == 0) {
                    throw new BizException("尚未购买该课程，无法学习");
                }
                insertLesson(userId, courseId, sectionId);
            }
        }

        LearningRecord record = recordMapper.selectOne(new LambdaQueryWrapper<LearningRecord>()
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getCourseId, courseId)
                .eq(LearningRecord::getSectionId, sectionId));

        // 播放位置不允许为负
        int safeMoment = moment == null ? 0 : Math.max(moment, 0);

        if (record == null) {
            record = new LearningRecord();
            record.setUserId(userId);
            record.setCourseId(courseId);
            record.setSectionId(sectionId);
            record.setMoment(safeMoment);
            record.setFinished(finished ? 1 : 0);
            if (finished) {
                record.setFinishTime(LocalDateTime.now());
            }
            recordMapper.insert(record);
        } else {
            // 进度只增不减：已学完的小节不会因为重新播放被改回未完成，播放位置取最大值
            int oldMoment = record.getMoment() == null ? 0 : record.getMoment();
            boolean alreadyFinished = record.getFinished() != null && record.getFinished() == 1;
            record.setMoment(Math.max(oldMoment, safeMoment));
            record.setFinished(alreadyFinished || finished ? 1 : 0);
            if (finished && record.getFinishTime() == null) {
                record.setFinishTime(LocalDateTime.now());
            }
            recordMapper.updateById(record);
        }

        // 该小节学完后，同步标记课表为已学
        if (finished) {
            LearningLesson lesson = lessonMapper.selectOne(new LambdaQueryWrapper<LearningLesson>()
                    .eq(LearningLesson::getUserId, userId)
                    .eq(LearningLesson::getCourseId, courseId)
                    .eq(LearningLesson::getSectionId, sectionId));
            if (lesson != null && lesson.getLearned() != 1) {
                lesson.setLearned(1);
                lessonMapper.updateById(lesson);
            }
            // 通知学习计划推进 cursor_day；监听方没有计划时会直接忽略
            this.eventPublisher.publishEvent(new LearningProgressEvent(userId, courseId, sectionId, true));
        }
    }

    /**
     * 是否已购买课程（课表里已有该课程记录）
     */
    public boolean hasPurchased(Long userId, Long courseId) {
        Long count = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId));
        return count != null && count > 0;
    }

    /**
     * 生成课表（支付成功后由交易服务调用）
     * 优先按 course_catalogue 的真实小节生成；无目录数据时回退为按 sectionNum 生成占位
     */
    public void generateLessons(Long userId, Long courseId, int sectionNum) {
        // 优先用真实目录小节
        List<CourseCatalogue> sections = catalogueMapper.selectList(new LambdaQueryWrapper<CourseCatalogue>()
                .eq(CourseCatalogue::getCourseId, courseId)
                .eq(CourseCatalogue::getCataType, 2)
                .orderByAsc(CourseCatalogue::getSort)
                .orderByAsc(CourseCatalogue::getId));
        if (!sections.isEmpty()) {
            for (CourseCatalogue section : sections) {
                insertLesson(userId, courseId, section.getId());
            }
            return;
        }

        // 回退：无目录数据时，按总节数生成占位课表（section_id=1..n 或 0）
        int n = sectionNum > 0 ? sectionNum : 1;
        for (int i = 1; i <= n; i++) {
            long sectionId = sectionNum > 0 ? i : 0L;
            insertLesson(userId, courseId, sectionId);
        }
    }

    /**
     * 撤销课表（管理员退款后调用）
     */
    public void revokeLessons(Long userId, Long courseId) {
        lessonMapper.delete(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId));
    }

    /**
     * 插入一条课表记录（唯一索引防重复）
     */
    private void insertLesson(Long userId, Long courseId, long sectionId) {
        Long exists = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .eq(LearningLesson::getSectionId, sectionId));
        if (exists != null && exists > 0) {
            return;
        }

        LearningLesson lesson = new LearningLesson();
        lesson.setUserId(userId);
        lesson.setCourseId(courseId);
        lesson.setSectionId(sectionId);
        lesson.setLearned(0);
        lessonMapper.insert(lesson);
    }
}
