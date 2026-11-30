package com.fy.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fy.common.result.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 后台权限拦截器：按路径前缀校验 JWT 中的角色
 *   /api/admin/**   -> 超级管理员(0)
 *   /api/ops/**     -> 运营(1)
 *   /api/teacher/** -> 讲师(3)
 *   /api/service/** -> 客服(5)
 * 超级管理员(0)拥有所有后台权限。
 *
 * 身份来自 AuthInterceptor 解析出的 JWT，不再信任 X-User-Role / X-User-Id 请求头。
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {
        // 放行 OPTIONS 预检请求（跨域用）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // 1. 根据路径判断该接口需要什么角色
        String uri = request.getRequestURI();
        int requiredRole;
        String roleName;
        if (uri.startsWith("/api/admin/")) {
            requiredRole = 0;
            roleName = "超级管理员";
        } else if (uri.startsWith("/api/ops/")) {
            requiredRole = 1;
            roleName = "运营";
        } else if (uri.startsWith("/api/teacher/")) {
            requiredRole = 3;
            roleName = "讲师";
        } else if (uri.startsWith("/api/service/")) {
            requiredRole = 5;
            roleName = "客服";
        } else {
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, Result.error(403, "未知的后台路径"));
            return false;
        }

        // 2. 取 AuthInterceptor 解析出的身份（token 缺失/过期/被篡改都会是 null）
        Long userId = (Long) request.getAttribute(AuthInterceptor.ATTR_USER_ID);
        Integer role = (Integer) request.getAttribute(AuthInterceptor.ATTR_USER_ROLE);
        if (userId == null || role == null) {
            writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, Result.error(401, "未登录或登录已过期"));
            return false;
        }

        // 3. 超级管理员(0)放行所有后台；其余角色必须匹配对应路径
        if (role != 0 && role != requiredRole) {
            writeJson(response, HttpServletResponse.SC_FORBIDDEN,
                    Result.error(403, "无权访问：" + roleName + "专属功能"));
            return false;
        }
        return true;
    }

    private void writeJson(HttpServletResponse response, int status, Result<?> result) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}
