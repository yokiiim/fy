package com.fy.common.context;

import com.fy.common.exception.BizException;

/**
 * 用户上下文（ThreadLocal）
 * AuthInterceptor 解析 JWT 后写入，业务代码直接从上下文取当前用户身份；
 * 不再信任请求参数或请求头里的 userId。
 */
public class UserContext {

    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Integer> ROLE = new ThreadLocal<>();

    public static void setUser(Long userId) {
        USER_ID.set(userId);
    }

    public static void setUser(Long userId, Integer role) {
        USER_ID.set(userId);
        ROLE.set(role);
    }

    public static Long getUser() {
        return USER_ID.get();
    }

    public static Integer getRole() {
        return ROLE.get();
    }

    /**
     * 需要登录的接口使用：未登录直接抛 401 业务异常
     */
    public static Long requireUserId() {
        Long userId = USER_ID.get();
        if (userId == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        return userId;
    }

    public static void remove() {
        USER_ID.remove();
        ROLE.remove();
    }
}
