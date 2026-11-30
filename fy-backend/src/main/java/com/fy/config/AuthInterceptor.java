package com.fy.config;

import com.fy.common.context.UserContext;
import com.fy.common.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录态解析拦截器（不负责拒绝请求）
 *
 * 从 Authorization: Bearer <token>（视频等无法带请求头的场景兼容 ?token=）解析 JWT，
 * 校验通过后把 userId / role 写入 request attribute 与 UserContext。
 * 解析失败不拦截，由需要登录的接口自行判断（UserContext.requireUserId）或后台拦截器拒绝。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_USER_ID = "currentUserId";
    public static final String ATTR_USER_ROLE = "currentUserRole";

    private static final String BEARER_PREFIX = "Bearer ";

    @Autowired
    private JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        JwtUtil.JwtUser user = jwtUtil.parseToken(resolveToken(request));
        if (user != null) {
            request.setAttribute(ATTR_USER_ID, user.userId());
            request.setAttribute(ATTR_USER_ROLE, user.role());
            UserContext.setUser(user.userId(), user.role());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        // 线程复用，必须清理 ThreadLocal，避免身份串号
        UserContext.remove();
    }

    /**
     * 提取 token：优先 Authorization 请求头，其次查询参数（video 标签无法自定义请求头）
     */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        String param = request.getParameter("token");
        return (param == null || param.isBlank()) ? null : param;
    }
}
