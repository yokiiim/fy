package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseRating;
import com.fy.course.mapper.CourseMapper;
import com.fy.course.mapper.CourseRatingMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 课程评分服务：学员评分（每人每课一次，可改分）、总分与 1~5 星分布
 */
@Service
public class CourseRatingService {

    @Autowired
    private CourseRatingMapper ratingMapper;

    @Autowired
    private CourseMapper courseMapper;

    /**
     * 评分 / 改分
     */
    public void rate(Long userId, Long courseId, Integer score) {
        if (score == null || score < 1 || score > 5) {
            throw new BizException("评分只能是 1~5 星");
        }
        CourseRating rating = ratingMapper.selectOne(new LambdaQueryWrapper<CourseRating>()
                .eq(CourseRating::getCourseId, courseId)
                .eq(CourseRating::getUserId, userId));
        if (rating == null) {
            rating = new CourseRating();
            rating.setCourseId(courseId);
            rating.setUserId(userId);
            rating.setScore(score);
            ratingMapper.insert(rating);
        } else {
            rating.setScore(score);
            ratingMapper.updateById(rating);
        }
        refreshCourseScore(courseId);
    }

    /**
     * 评分汇总：总人数、平均分（总分）、1~5 星人数分布
     */
    public Map<String, Object> summary(Long courseId) {
        List<CourseRating> ratings = ratingMapper.selectList(new LambdaQueryWrapper<CourseRating>()
                .eq(CourseRating::getCourseId, courseId));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ratingCount", ratings.size());

        double avg = ratings.isEmpty() ? 0
                : ratings.stream().mapToInt(CourseRating::getScore).average().orElse(0);
        result.put("avgScore", Math.round(avg * 10) / 10.0);

        Map<Integer, Long> dist = ratings.stream()
                .collect(Collectors.groupingBy(CourseRating::getScore, Collectors.counting()));
        Map<String, Object> distribution = new LinkedHashMap<>();
        for (int i = 1; i <= 5; i++) {
            distribution.put(i + "星", dist.getOrDefault(i, 0L));
        }
        result.put("distribution", distribution);
        return result;
    }

    /**
     * 把平均分写回 course_info.score 做冗余（×10，45=4.5 星），课程列表直接展示
     */
    private void refreshCourseScore(Long courseId) {
        List<CourseRating> ratings = ratingMapper.selectList(new LambdaQueryWrapper<CourseRating>()
                .eq(CourseRating::getCourseId, courseId));
        if (ratings.isEmpty()) {
            return;
        }
        double avg = ratings.stream().mapToInt(CourseRating::getScore).average().orElse(0);
        Course course = new Course();
        course.setId(courseId);
        course.setScore((int) Math.round(avg * 10));
        courseMapper.updateById(course);
    }
}
