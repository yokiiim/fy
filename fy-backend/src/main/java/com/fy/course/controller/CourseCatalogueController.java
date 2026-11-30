package com.fy.course.controller;

import com.fy.common.result.Result;
import com.fy.course.service.CourseCatalogueService;
import com.fy.course.vo.CourseCatalogueVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 课程目录接口（路径 /api/course/**，不拦截）
 */
@RestController
@RequestMapping("/api/course")
public class CourseCatalogueController {

    @Autowired
    private CourseCatalogueService catalogueService;

    /**
     * 课程目录树（章 -> 小节，小节带 free 试看标记）
     * GET /api/course/1/catalogue
     */
    @GetMapping("/{courseId}/catalogue")
    public Result<List<CourseCatalogueVO>> catalogue(@PathVariable Long courseId) {
        return Result.success(catalogueService.catalogueTree(courseId));
    }
}
