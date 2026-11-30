package com.fy.course.service;

import com.fy.course.entity.Course;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.mapper.CourseTeacherMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 课程详情聚合服务：一次返回课程 + 讲师 + 目录 + 评分汇总 + 最新评价
 */
@Service
public class CourseDetailService {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseCatalogueService catalogueService;

    @Autowired
    private CourseRatingService ratingService;

    @Autowired
    private CourseReviewService reviewService;

    @Autowired
    private CourseTeacherMapper teacherMapper;

    public Map<String, Object> detail(Long courseId) {
        Course course = courseService.getById(courseId);
        CourseTeacher teacher = course.getTeacherId() == null ? null : teacherMapper.selectById(course.getTeacherId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("course", course);
        result.put("teacher", teacher);
        result.put("catalogue", catalogueService.catalogueTree(courseId));
        result.put("rating", ratingService.summary(courseId));
        result.put("reviews", reviewService.pageTopReviews(courseId, 1, 5));
        return result;
    }
}
