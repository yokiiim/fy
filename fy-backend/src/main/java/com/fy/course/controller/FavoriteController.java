package com.fy.course.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.course.entity.Course;
import com.fy.course.service.FavoriteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 课程收藏 + 购物车接口（路径 /api/course/**）
 * 当前用户取自 JWT。
 */
@RestController
@RequestMapping("/api/course")
public class FavoriteController {

    @Autowired
    private FavoriteService favoriteService;

    // ===== 收藏 =====

    /**
     * 收藏/取消（重复点击=取消）
     * POST /api/course/1/favorite
     */
    @PostMapping("/{courseId}/favorite")
    public Result<Boolean> toggleFavorite(@PathVariable Long courseId) {
        return Result.success(favoriteService.toggleFavorite(UserContext.requireUserId(), courseId));
    }

    /**
     * 我的收藏
     * GET /api/course/favorites
     */
    @GetMapping("/favorites")
    public Result<List<Course>> myFavorites() {
        return Result.success(favoriteService.myFavorites(UserContext.requireUserId()));
    }

    // ===== 购物车 =====

    /**
     * 加入购物车
     * POST /api/course/1/cart
     */
    @PostMapping("/{courseId}/cart")
    public Result<Void> addCart(@PathVariable Long courseId) {
        favoriteService.addCart(UserContext.requireUserId(), courseId);
        return Result.success();
    }

    /**
     * 我的购物车
     * GET /api/course/cart
     */
    @GetMapping("/cart")
    public Result<List<Course>> myCart() {
        return Result.success(favoriteService.myCart(UserContext.requireUserId()));
    }

    /**
     * 移除购物车
     * DELETE /api/course/cart/1
     */
    @DeleteMapping("/cart/{courseId}")
    public Result<Void> removeCart(@PathVariable Long courseId) {
        favoriteService.removeCart(UserContext.requireUserId(), courseId);
        return Result.success();
    }
}
