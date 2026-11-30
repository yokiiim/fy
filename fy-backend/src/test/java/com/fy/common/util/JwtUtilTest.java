package com.fy.common.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtUtil 单元测试：不启动 Spring、不连数据库，纯逻辑验证
 */
class JwtUtilTest {

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        this.jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(this.jwtUtil, "secret", "unit-test-secret-key");
        ReflectionTestUtils.setField(this.jwtUtil, "expireSeconds", 3600L);
    }

    @Test
    @DisplayName("签发后可以解析出相同身份")
    void 签发后可以解析出相同身份() {
        String token = this.jwtUtil.createToken(7L, 2);

        JwtUtil.JwtUser user = this.jwtUtil.parseToken(token);

        assertThat(user).isNotNull();
        assertThat(user.userId()).isEqualTo(7L);
        assertThat(user.role()).isEqualTo(2);
    }

    @Test
    @DisplayName("空 token 解析返回 null，而不是抛异常")
    void 空token返回null() {
        assertThat(this.jwtUtil.parseToken(null)).isNull();
        assertThat(this.jwtUtil.parseToken("")).isNull();
        assertThat(this.jwtUtil.parseToken("   ")).isNull();
    }

    @Test
    @DisplayName("篡改 payload 后验签失败，解析返回 null")
    void 篡改token返回null() {
        String token = this.jwtUtil.createToken(7L, 2);
        String[] parts = token.split("\\.");
        String payload = parts[1];
        // 改掉 payload 最后一个字符，模拟把 role 从 2 改成 0 的越权尝试
        String tamperedPayload = payload.substring(0, payload.length() - 1)
                + (payload.endsWith("A") ? "B" : "A");
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThat(this.jwtUtil.parseToken(tampered)).isNull();
    }

    @Test
    @DisplayName("签名密钥不一致时解析返回 null")
    void 密钥不一致返回null() {
        String token = this.jwtUtil.createToken(7L, 2);

        JwtUtil other = new JwtUtil();
        ReflectionTestUtils.setField(other, "secret", "another-secret-key");
        ReflectionTestUtils.setField(other, "expireSeconds", 3600L);

        assertThat(other.parseToken(token)).isNull();
    }

    @Test
    @DisplayName("过期 token 解析返回 null")
    void 过期token返回null() {
        ReflectionTestUtils.setField(this.jwtUtil, "expireSeconds", -10L);
        String expired = this.jwtUtil.createToken(7L, 2);

        assertThat(this.jwtUtil.parseToken(expired)).isNull();
    }
}
