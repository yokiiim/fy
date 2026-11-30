package com.fy.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.course.entity.CourseFavorite;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CourseFavoriteMapper extends BaseMapper<CourseFavorite> {

    /**
     * 重新激活已逻辑删除的收藏记录
     * user_id + course_id 有唯一索引，取消收藏后再次收藏不能直接 insert
     */
    @Update("UPDATE course_favorite SET deleted = 0 WHERE user_id = #{userId} AND course_id = #{courseId} AND deleted = 1")
    int restore(@Param("userId") Long userId, @Param("courseId") Long courseId);
}
