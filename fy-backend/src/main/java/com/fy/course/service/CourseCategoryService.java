package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.course.entity.CourseCategory;
import com.fy.course.mapper.CourseCategoryMapper;
import com.fy.course.vo.CategoryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 课程分类服务：构建三级分类树
 */
@Service
public class CourseCategoryService {

    @Autowired
    private CourseCategoryMapper categoryMapper;

    /**
     * 查询启用状态的分类树（一级 -> 二级 -> 三级）
     */
    public List<CategoryVO> tree() {
        List<CourseCategory> all = categoryMapper.selectList(new LambdaQueryWrapper<CourseCategory>()
                .eq(CourseCategory::getStatus, 1)
                .orderByAsc(CourseCategory::getPriority)
                .orderByAsc(CourseCategory::getId));

        List<CategoryVO> roots = new ArrayList<>();
        for (CourseCategory category : all) {
            if (category.getParentId() != null && category.getParentId() == 0) {
                roots.add(buildNode(category, all));
            }
        }
        return roots;
    }

    /** 递归组装子节点 */
    private CategoryVO buildNode(CourseCategory category, List<CourseCategory> all) {
        CategoryVO vo = new CategoryVO();
        vo.setId(category.getId());
        vo.setName(category.getName());
        vo.setLevel(category.getLevel());

        List<CategoryVO> children = new ArrayList<>();
        for (CourseCategory child : all) {
            if (category.getId().equals(child.getParentId())) {
                children.add(buildNode(child, all));
            }
        }
        vo.setChildren(children);
        return vo;
    }
}
