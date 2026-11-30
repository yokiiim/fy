package com.fy.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置：注册 JWT 解析拦截器与后台权限拦截器
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private AuthInterceptor authInterceptor;

    @Autowired
    private AdminInterceptor adminInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 全量接口解析 JWT，写入当前登录身份（不拒绝请求）
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**", "/chat/**")
                .excludePathPatterns(
                        "/error",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                )
                .order(0);

        // 2. 后台接口按 token 中的角色鉴权
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns(
                        "/api/admin/**",      // 超级管理员
                        "/api/ops/**",        // 运营
                        "/api/teacher/**",    // 讲师
                        "/api/service/**"     // 客服
                )
                .excludePathPatterns(
                        "/api/admin/login",   // 管理员登录放行
                        "/error",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                )
                .order(1);
    }
}
