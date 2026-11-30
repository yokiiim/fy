package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseSession;
import com.fy.course.entity.CourseSessionEnroll;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.mapper.CourseMapper;
import com.fy.course.mapper.CourseSessionEnrollMapper;
import com.fy.course.mapper.CourseSessionMapper;
import com.fy.course.mapper.CourseTeacherMapper;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.mapper.LearningLessonMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 线下课程场次服务：场次管理 + 学员报名
 */
@Service
public class CourseSessionService {

    @Autowired
    private CourseSessionMapper sessionMapper;

    @Autowired
    private CourseSessionEnrollMapper enrollMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private CourseTeacherMapper teacherMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LearningLessonMapper lessonMapper;

    /**
     * 某课程的场次列表（按开始时间排序）
     */
    public List<CourseSession> listByCourse(Long courseId) {
        return sessionMapper.selectList(new LambdaQueryWrapper<CourseSession>()
                .eq(CourseSession::getCourseId, courseId)
                .orderByAsc(CourseSession::getStartTime));
    }

    /**
     * 讲师创建场次（只能给自己的线下课程创建）
     */
    public void create(Long userId, CourseSession session) {
        if (session.getCourseId() == null) {
            throw new BizException("课程ID不能为空");
        }
        Course course = courseMapper.selectById(session.getCourseId());
        if (course == null) {
            throw new BizException("课程不存在");
        }
        if (course.getCourseMode() == null || course.getCourseMode() != 2) {
            throw new BizException("只有线下课程才能创建场次");
        }

        CourseTeacher teacher = teacherMapper.selectOne(new LambdaQueryWrapper<CourseTeacher>()
                .eq(CourseTeacher::getUserId, userId));
        if (teacher == null || !teacher.getId().equals(course.getTeacherId())) {
            throw new BizException("只能给自己的课程创建场次");
        }

        session.setId(null);
        session.setEnrolled(0);
        session.setStatus(1);
        sessionMapper.insert(session);
    }

    /**
     * 学员报名（校验状态、容量、防重复，人数 +1）
     */
    @Transactional
    public void enroll(Long userId, Long sessionId) {
        CourseSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BizException("场次不存在");
        }
        if (session.getStatus() == null || session.getStatus() != 1) {
            throw new BizException("该场次已截止报名");
        }

        // 付费课程需先购买（课表里有该课程记录即视为已购买）
        Course course = courseMapper.selectById(session.getCourseId());
        if (course != null && (course.getIsFree() == null || course.getIsFree() != 1)) {
            Long bought = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                    .eq(LearningLesson::getCourseId, session.getCourseId())
                    .eq(LearningLesson::getUserId, userId));
            if (bought == null || bought == 0) {
                throw new BizException("请先购买该课程后再报名");
            }
        }

        int capacity = session.getCapacity() == null ? 0 : session.getCapacity();
        int enrolled = session.getEnrolled() == null ? 0 : session.getEnrolled();
        if (capacity > 0 && enrolled >= capacity) {
            throw new BizException("该场次已满员");
        }

        Long exists = enrollMapper.selectCount(new LambdaQueryWrapper<CourseSessionEnroll>()
                .eq(CourseSessionEnroll::getSessionId, sessionId)
                .eq(CourseSessionEnroll::getUserId, userId));
        if (exists != null && exists > 0) {
            throw new BizException("已报名过该场次");
        }

        CourseSessionEnroll enroll = new CourseSessionEnroll();
        enroll.setSessionId(sessionId);
        enroll.setCourseId(session.getCourseId());
        enroll.setUserId(userId);
        enrollMapper.insert(enroll);

        enrolled += 1;
        session.setEnrolled(enrolled);
        if (capacity > 0 && enrolled >= capacity) {
            session.setStatus(2); // 满员
        }
        sessionMapper.updateById(session);
    }

    /**
     * 学员已报名的场次 ID（可按课程过滤）
     */
    public List<Long> myEnrolledSessionIds(Long userId, Long courseId) {
        LambdaQueryWrapper<CourseSessionEnroll> wrapper = new LambdaQueryWrapper<CourseSessionEnroll>()
                .eq(CourseSessionEnroll::getUserId, userId)
                .eq(courseId != null, CourseSessionEnroll::getCourseId, courseId);
        return enrollMapper.selectList(wrapper).stream()
                .map(CourseSessionEnroll::getSessionId)
                .collect(Collectors.toList());
    }

    /**
     * 场次报名名单（带学员昵称）
     */
    public List<Map<String, Object>> enrollList(Long sessionId) {
        List<CourseSessionEnroll> enrolls = enrollMapper.selectList(new LambdaQueryWrapper<CourseSessionEnroll>()
                .eq(CourseSessionEnroll::getSessionId, sessionId)
                .orderByAsc(CourseSessionEnroll::getCreateTime));
        if (enrolls.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> userIds = enrolls.stream().map(CourseSessionEnroll::getUserId).collect(Collectors.toSet());
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<Map<String, Object>> result = new ArrayList<>();
        for (CourseSessionEnroll e : enrolls) {
            User u = userMap.get(e.getUserId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", e.getUserId());
            row.put("nickname", u == null ? "未知" : u.getNickname());
            row.put("enrollTime", e.getCreateTime());
            result.add(row);
        }
        return result;
    }
}
