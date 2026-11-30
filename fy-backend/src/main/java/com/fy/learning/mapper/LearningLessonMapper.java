package com.fy.learning.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.learning.entity.LearningLesson;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface LearningLessonMapper extends BaseMapper<LearningLesson> {
}
