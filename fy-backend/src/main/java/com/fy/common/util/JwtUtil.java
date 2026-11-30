package com.fy.common.util;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.date.DateUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具：签发 / 解析 / 校验
 * 使用 hutool-jwt（hutool-all 自带，无需额外依赖），HS256 签名。
 *
 * token 载荷：userId(用户ID) + role(角色) + iat(签发时间) + exp(过期时间)
 */
@Component
public class JwtUtil {

    /** 签名密钥，必须与校验端一致；生产环境通过环境变量注入 */
    @Value("${fy.jwt.secret}")
    private String secret;

    /** token 有效期（秒），默认 7 天 */
    @Value("${fy.jwt.expire-seconds:604800}")
    private long expireSeconds;

    /**
     * 签发 token
     */
    public String createToken(Long userId, Integer role) {
        long now = System.currentTimeMillis();
        return JWT.create()
                .setPayload("userId", userId)
                .setPayload("role", role)
                .setIssuedAt(new Date(now))
                .setExpiresAt(new Date(now + expireSeconds * 1000))
                .setKey(secret.getBytes(StandardCharsets.UTF_8))
                .sign();
    }

    /**
     * 解析并校验 token（签名 + 过期时间）
     * 校验失败返回 null，由调用方决定如何响应
     */
    public JwtUser parseToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            JWT jwt = JWT.of(token).setKey(secret.getBytes(StandardCharsets.UTF_8));
            if (!jwt.verify()) {
                return null;
            }
            // 校验 exp / nbf，过期会抛 ValidateException
            JWTValidator.of(jwt).validateDate(DateUtil.date());
            Long userId = Convert.toLong(jwt.getPayload("userId"));
            Integer role = Convert.toInt(jwt.getPayload("role"));
            if (userId == null || role == null) {
                return null;
            }
            return new JwtUser(userId, role);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * token 中解析出的身份信息
     */
    public record JwtUser(Long userId, Integer role) {
    }
}
