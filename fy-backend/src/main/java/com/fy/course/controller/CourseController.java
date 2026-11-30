package com.fy.course.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.result.Result;
import com.fy.course.entity.Course;
import com.fy.course.service.CourseCategoryService;
import com.fy.course.service.CourseDetailService;
import com.fy.course.service.CourseService;
import com.fy.course.vo.CategoryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 课程接口
 */
@RestController
@RequestMapping("/api/course")
public class CourseController {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseDetailService courseDetailService;

    @Autowired
    private CourseCategoryService courseCategoryService;

    /**
     * 课程分类树（一级 -> 二级 -> 三级）
     * GET /api/course/categories
     */
    @GetMapping("/categories")
    public Result<List<CategoryVO>> categories() {
        return Result.success(courseCategoryService.tree());
    }

    /**
     * 课程详情（走缓存）
     * GET /api/course/1
     */
    @GetMapping("/{id:\\d+}")
    public Result<Course> getById(@PathVariable Long id) {
        return Result.success(courseService.getById(id));
    }

    /**
     * 课程详情聚合（课程 + 讲师 + 目录 + 评分汇总 + 最新评价）
     * GET /api/course/1/detail
     */
    @GetMapping("/{id:\\d+}/detail")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(courseDetailService.detail(id));
    }

    /**
     * 分页列表 / 搜索（支持关键词、三级分类、授课方式筛选）
     * GET /api/course/page?pageNum=1&pageSize=10&keyword=Redis&firstCateId=2&courseMode=1
     */
    @GetMapping("/page")
    public Result<Page<Course>> page(@RequestParam(defaultValue = "1") int pageNum,
                                     @RequestParam(defaultValue = "10") int pageSize,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) Long firstCateId,
                                     @RequestParam(required = false) Long secondCateId,
                                     @RequestParam(required = false) Long thirdCateId,
                                     @RequestParam(required = false) Integer courseMode) {
        return Result.success(courseService.search(pageNum, pageSize, keyword,
                firstCateId, secondCateId, thirdCateId, courseMode));
    }

    /**
     * 上报学习行为（更新排行榜）
     * POST /api/course/1/study
     */
    @PostMapping("/{id:\\d+}/study")
    public Result<Void> study(@PathVariable Long id) {
        courseService.recordStudy(id);
        return Result.success();
    }

    /**
     * 热门课程排行榜
     * GET /api/course/hot?topN=10
     */
    @GetMapping("/hot")
    public Result<Set<ZSetOperations.TypedTuple<Object>>> hot(@RequestParam(defaultValue = "10") int topN) {
        return Result.success(courseService.getHotRank(topN));
    }
}
