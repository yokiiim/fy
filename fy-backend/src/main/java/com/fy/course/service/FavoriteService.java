package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.entity.CourseCart;
import com.fy.course.entity.CourseFavorite;
import com.fy.course.mapper.CourseCartMapper;
import com.fy.course.mapper.CourseFavoriteMapper;
import com.fy.course.mapper.CourseMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 课程收藏 + 购物车服务
 */
@Service
public class FavoriteService {

    @Autowired
    private CourseFavoriteMapper favoriteMapper;

    @Autowired
    private CourseCartMapper cartMapper;

    @Autowired
    private CourseMapper courseMapper;

    // ===== 收藏 =====

    /**
     * 收藏/取消（重复点击=取消），返回是否已收藏
     */
    public boolean toggleFavorite(Long userId, Long courseId) {
        CourseFavorite existing = favoriteMapper.selectOne(new LambdaQueryWrapper<CourseFavorite>()
                .eq(CourseFavorite::getUserId, userId)
                .eq(CourseFavorite::getCourseId, courseId));
        if (existing != null) {
            favoriteMapper.deleteById(existing.getId());
            return false;
        }
        // 之前取消过收藏：唯一索引冲突，改为重新激活逻辑删除的记录
        if (favoriteMapper.restore(userId, courseId) > 0) {
            return true;
        }
        CourseFavorite f = new CourseFavorite();
        f.setUserId(userId);
        f.setCourseId(courseId);
        favoriteMapper.insert(f);
        return true;
    }

    /**
     * 收藏（幂等，不取消）：供 Agent 写操作调用，重复执行不会变成「取消收藏」
     */
    public boolean addFavorite(Long userId, Long courseId) {
        if (courseMapper.selectById(courseId) == null) {
            throw new BizException("课程不存在");
        }
        Long exists = favoriteMapper.selectCount(new LambdaQueryWrapper<CourseFavorite>()
                .eq(CourseFavorite::getUserId, userId)
                .eq(CourseFavorite::getCourseId, courseId));
        if (exists != null && exists > 0) {
            return true;
        }
        if (favoriteMapper.restore(userId, courseId) > 0) {
            return true;
        }
        CourseFavorite f = new CourseFavorite();
        f.setUserId(userId);
        f.setCourseId(courseId);
        favoriteMapper.insert(f);
        return true;
    }

    /**
     * 我的收藏（返回课程列表）
     */
    public List<Course> myFavorites(Long userId) {        List<CourseFavorite> favorites = favoriteMapper.selectList(new LambdaQueryWrapper<CourseFavorite>()
                .eq(CourseFavorite::getUserId, userId)
                .orderByDesc(CourseFavorite::getId));
        if (favorites.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> courseIds = favorites.stream().map(CourseFavorite::getCourseId).collect(Collectors.toList());
        return courseMapper.selectBatchIds(courseIds);
    }

    // ===== 购物车 =====

    /**
     * 加入购物车
     */
    public void addCart(Long userId, Long courseId) {
        if (courseMapper.selectById(courseId) == null) {
            throw new BizException("课程不存在");
        }
        Long exists = cartMapper.selectCount(new LambdaQueryWrapper<CourseCart>()
                .eq(CourseCart::getUserId, userId)
                .eq(CourseCart::getCourseId, courseId));
        if (exists != null && exists > 0) {
            throw new BizException("已在购物车中");
        }
        // 之前移除过：唯一索引冲突，改为重新激活逻辑删除的记录
        if (cartMapper.restore(userId, courseId) > 0) {
            return;
        }
        CourseCart c = new CourseCart();
        c.setUserId(userId);
        c.setCourseId(courseId);
        cartMapper.insert(c);
    }

    /**
     * 我的购物车（返回课程列表）
     */
    public List<Course> myCart(Long userId) {
        List<CourseCart> carts = cartMapper.selectList(new LambdaQueryWrapper<CourseCart>()
                .eq(CourseCart::getUserId, userId)
                .orderByDesc(CourseCart::getId));
        if (carts.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> courseIds = carts.stream().map(CourseCart::getCourseId).collect(Collectors.toList());
        return courseMapper.selectBatchIds(courseIds);
    }

    /**
     * 移除购物车
     */
    public void removeCart(Long userId, Long courseId) {
        cartMapper.delete(new LambdaQueryWrapper<CourseCart>()
                .eq(CourseCart::getUserId, userId)
                .eq(CourseCart::getCourseId, courseId));
    }
}
