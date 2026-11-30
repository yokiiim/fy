package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseCatalogue;
import com.fy.course.mapper.CourseCatalogueMapper;
import com.fy.course.mapper.CourseMapper;
import com.fy.course.vo.CourseCatalogueVO;
import com.fy.learning.entity.LearningLesson;
import com.fy.learning.mapper.LearningLessonMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 课程目录服务：目录树查询 + 视频播放资格校验
 */
@Service
public class CourseCatalogueService {

    @Autowired
    private CourseCatalogueMapper catalogueMapper;

    @Autowired
    private LearningLessonMapper lessonMapper;

    @Autowired
    private CourseMapper courseMapper;

    /**
     * 课程目录树（章 -> 小节）
     */
    public List<CourseCatalogueVO> catalogueTree(Long courseId) {
        List<CourseCatalogue> list = catalogueMapper.selectList(new LambdaQueryWrapper<CourseCatalogue>()
                .eq(CourseCatalogue::getCourseId, courseId)
                .orderByAsc(CourseCatalogue::getSort)
                .orderByAsc(CourseCatalogue::getId));

        List<CourseCatalogueVO> chapters = new ArrayList<>();
        Map<Long, CourseCatalogueVO> chapterMap = new LinkedHashMap<>();

        // 第一遍：收集章（顶级）
        for (CourseCatalogue c : list) {
            if (c.getCataType() != null && c.getCataType() == 1) {
                CourseCatalogueVO vo = toVO(c);
                chapterMap.put(c.getId(), vo);
                chapters.add(vo);
            }
        }

        // 第二遍：把小节挂到对应章下
        for (CourseCatalogue c : list) {
            if (c.getCataType() != null && c.getCataType() == 2) {
                CourseCatalogueVO vo = toVO(c);
                CourseCatalogueVO parent = chapterMap.get(c.getParentId());
                if (parent != null) {
                    if (parent.getChildren() == null) {
                        parent.setChildren(new ArrayList<>());
                    }
                    parent.getChildren().add(vo);
                } else {
                    chapters.add(vo); // 无父章的散装小节，直接放顶层
                }
            }
        }
        return chapters;
    }

    /**
     * 校验视频播放资格：免费试看 或 已购买该小节
     * 返回该小节记录（含 media_url）
     */
    public CourseCatalogue checkPlayable(Long sectionId, Long userId) {
        CourseCatalogue section = catalogueMapper.selectById(sectionId);
        if (section == null || section.getCataType() == null || section.getCataType() != 2) {
            throw new BizException("小节不存在");
        }

        // 免费试看直接放行
        if (section.getFree() != null && section.getFree() == 1) {
            return section;
        }

        // 课程整体免费：全部小节放行（不依赖课表，也不依赖小节 free 标记）
        Course course = courseMapper.selectById(section.getCourseId());
        if (course != null && course.getIsFree() != null && course.getIsFree() == 1) {
            return section;
        }

        // 游客（未登录）：只允许播放免费试看及免费课程
        if (userId == null) {
            throw new BizException("登录后才能观看该小节");
        }

        // 已购买校验：课表里有该课程任意小节即视为已购买该课程
        // （按课程维度判断，避免课程后续新增小节时老学员被误判为未购买）
        Long count = lessonMapper.selectCount(new LambdaQueryWrapper<LearningLesson>()
                .eq(LearningLesson::getCourseId, section.getCourseId())
                .eq(LearningLesson::getUserId, userId));
        if (count == null || count == 0) {
            throw new BizException("尚未购买该课程，无法观看");
        }
        return section;
    }

    private CourseCatalogueVO toVO(CourseCatalogue c) {
        CourseCatalogueVO vo = new CourseCatalogueVO();
        vo.setId(c.getId());
        vo.setName(c.getName());
        vo.setCataType(c.getCataType());
        vo.setParentId(c.getParentId());
        vo.setDuration(c.getDuration());
        vo.setFree(c.getFree());
        vo.setSort(c.getSort());
        return vo;
    }
}
