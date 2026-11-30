package com.fy.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.course.entity.CourseCart;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CourseCartMapper extends BaseMapper<CourseCart> {

    /**
     * 重新激活已逻辑删除的购物车记录
     * user_id + course_id 有唯一索引，移除后再次加入不能直接 insert
     */
    @Update("UPDATE course_cart SET deleted = 0 WHERE user_id = #{userId} AND course_id = #{courseId} AND deleted = 1")
    int restore(@Param("userId") Long userId, @Param("courseId") Long courseId);
}
