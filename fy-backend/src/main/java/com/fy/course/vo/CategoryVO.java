package com.fy.course.vo;

import lombok.Data;

import java.util.List;

/**
 * 课程分类树节点
 */
@Data
public class CategoryVO {

    private Long id;

    private String name;

    private Integer level;

    private List<CategoryVO> children;
}
