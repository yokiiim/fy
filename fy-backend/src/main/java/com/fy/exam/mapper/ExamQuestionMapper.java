package com.fy.exam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.exam.entity.ExamQuestion;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ExamQuestionMapper extends BaseMapper<ExamQuestion> {
}
