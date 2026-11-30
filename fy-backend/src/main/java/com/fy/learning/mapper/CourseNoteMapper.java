package com.fy.learning.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.learning.entity.CourseNote;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CourseNoteMapper extends BaseMapper<CourseNote> {
}
