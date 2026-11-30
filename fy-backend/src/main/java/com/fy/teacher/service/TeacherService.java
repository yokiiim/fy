package com.fy.teacher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.mapper.CourseMapper;
import com.fy.course.mapper.CourseTeacherMapper;
import com.fy.exam.entity.ExamRecord;
import com.fy.exam.mapper.ExamRecordMapper;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.mapper.LearningLessonMapper;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.entity.TradeOrderDetail;
import com.fy.trade.mapper.TradeOrderDetailMapper;
import com.fy.trade.mapper.TradeOrderMapper;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 讲师工作台服务：我的课程、我的学员、学习进度统计、成绩分析
 * 说明：course_info.teacher_id 指向 course_teacher.id（讲师表主键），
 *       而 JWT 中的 userId 是 user_info.id，需先通过 user_id 找到讲师记录。
 */
@Service
public class TeacherService {

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private CourseTeacherMapper teacherMapper;

    @Autowired
    private TradeOrderMapper orderMapper;

    @Autowired
    private TradeOrderDetailMapper orderDetailMapper;

    @Autowired
    private LearningLessonMapper lessonMapper;

    @Autowired
    private ExamRecordMapper examRecordMapper;

    @Autowired
    private UserMapper userMapper;

    /**
     * 根据用户 id 找到讲师记录
     */
    private CourseTeacher getTeacher(Long userId) {
        return teacherMapper.selectOne(new LambdaQueryWrapper<CourseTeacher>()
                .eq(CourseTeacher::getUserId, userId));
    }

    /**
     * 校验课程是否归属于该讲师（user_info.id -> course_teacher -> course_info.teacher_id）
     * 超管不走此校验，由调用方决定
     */
    public void assertCourseOwner(Long userId, Long courseId) {
        CourseTeacher teacher = userId == null ? null : getTeacher(userId);
        Course course = courseId == null ? null : courseMapper.selectById(courseId);
        if (teacher == null || course == null
                || !teacher.getId().equals(course.getTeacherId())) {
            throw new BizException("无权操作该课程：仅课程所属讲师可操作");
        }
    }

    /**
     * 我的课程列表
     */
    public List<Course> myCourses(Long userId) {
        CourseTeacher teacher = getTeacher(userId);
        if (teacher == null) {
            return Collections.emptyList();
        }
        return courseMapper.selectList(new LambdaQueryWrapper<Course>()
                .eq(Course::getTeacherId, teacher.getId())
                .orderByDesc(Course::getCreateTime));
    }

    /**
     * 我的学员（购买了我课程且已支付的学员，去重）
     */
    public List<User> myStudents(Long userId) {
        CourseTeacher teacher = getTeacher(userId);
        if (teacher == null) {
            return Collections.emptyList();
        }

        // 1. 我的课程 id 集合
        List<Course> courses = myCourses(userId);
        if (courses.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> courseIds = courses.stream().map(Course::getId).collect(Collectors.toList());

        // 2. 已支付的课程订单
        List<TradeOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderType, 1)
                .eq(TradeOrder::getStatus, 2));
        if (orders.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> orderIds = orders.stream().map(TradeOrder::getId).collect(Collectors.toList());

        // 3. 订单明细里属于我课程的学员
        List<TradeOrderDetail> details = orderDetailMapper.selectList(
                new LambdaQueryWrapper<TradeOrderDetail>()
                        .in(TradeOrderDetail::getOrderId, orderIds)
                        .in(TradeOrderDetail::getItemId, courseIds));
        Set<Long> userIds = details.stream()
                .map(TradeOrderDetail::getUserId)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Collections.emptyList();
        }
        return userMapper.selectBatchIds(userIds);
    }

    /**
     * 学员学习进度统计（按课程）
     * 返回每个学员：总节数、已学节数、进度百分比
     */
    public List<Map<String, Object>> studentProgress(Long courseId) {
        List<LearningLesson> lessons = lessonMapper.selectList(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getCourseId, courseId));

        // userId -> [总节数, 已学节数]
        Map<Long, int[]> stats = new LinkedHashMap<>();
        for (LearningLesson lesson : lessons) {
            int[] arr = stats.computeIfAbsent(lesson.getUserId(), k -> new int[2]);
            arr[0]++;
            if (lesson.getLearned() != null && lesson.getLearned() == 1) {
                arr[1]++;
            }
        }
        if (stats.isEmpty()) {
            return Collections.emptyList();
        }

        // 查用户昵称
        Map<Long, User> userMap = userMapper.selectBatchIds(stats.keySet()).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<Long, int[]> entry : stats.entrySet()) {
            Long userId = entry.getKey();
            int total = entry.getValue()[0];
            int learned = entry.getValue()[1];
            User user = userMap.get(userId);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", userId);
            row.put("nickname", user == null ? "未知" : user.getNickname());
            row.put("totalSection", total);
            row.put("learnedSection", learned);
            double percent = total == 0 ? 0 : Math.round(learned * 1000.0 / total) / 10.0;
            row.put("progressPercent", percent);
            result.add(row);
        }

        // 按进度倒序
        result.sort((a, b) -> Double.compare(
                (Double) b.get("progressPercent"), (Double) a.get("progressPercent")));
        return result;
    }

    /**
     * 考试成绩分析（按课程）
     * 返回：参考人数、平均分、最高分、最低分、及格人数、及格率
     */
    public Map<String, Object> examAnalysis(Long courseId) {
        List<ExamRecord> records = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getCourseId, courseId));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("courseId", courseId);
        result.put("studentCount", records.size());

        if (records.isEmpty()) {
            result.put("avgScore", BigDecimal.ZERO);
            result.put("maxScore", BigDecimal.ZERO);
            result.put("minScore", BigDecimal.ZERO);
            result.put("passCount", 0);
            result.put("passRate", 0.0);
            return result;
        }

        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal max = null;
        BigDecimal min = null;
        int passCount = 0;
        for (ExamRecord record : records) {
            BigDecimal score = record.getScore() == null ? BigDecimal.ZERO : record.getScore();
            sum = sum.add(score);
            if (max == null || score.compareTo(max) > 0) max = score;
            if (min == null || score.compareTo(min) < 0) min = score;
            if (record.getPassed() != null && record.getPassed() == 1) passCount++;
        }

        int n = records.size();
        result.put("avgScore", sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP));
        result.put("maxScore", max);
        result.put("minScore", min);
        result.put("passCount", passCount);
        result.put("passRate", Math.round(passCount * 1000.0 / n) / 10.0);
        return result;
    }
}
