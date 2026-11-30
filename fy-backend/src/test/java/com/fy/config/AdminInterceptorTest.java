package com.fy.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 后台鉴权矩阵：/api/admin、/api/ops、/api/teacher、/api/service 的越权拦截规则
 * 直接调用拦截器，不启动 Spring、不连数据库
 */
class AdminInterceptorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private AdminInterceptor interceptor;

    @BeforeEach
    void setUp() {
        this.interceptor = new AdminInterceptor();
        ReflectionTestUtils.setField(this.interceptor, "objectMapper", this.objectMapper);
    }

    /**
     * 用例说明、URI、登录用户 id、角色、期望 HTTP 状态、期望是否放行
     */
    static Stream<Arguments> roleMatrix() {
        return Stream.of(
                Arguments.of("未登录访问超管接口", "/api/admin/orders", null, null, 401, false),
                Arguments.of("运营越权访问超管接口", "/api/admin/orders", 7L, 1, 403, false),
                Arguments.of("学员越权访问超管接口", "/api/admin/orders", 7L, 2, 403, false),
                Arguments.of("讲师越权访问运营接口", "/api/ops/teachers", 7L, 3, 403, false),
                Arguments.of("运营越权访问讲师接口", "/api/teacher/homework", 7L, 1, 403, false),
                Arguments.of("运营访问运营接口", "/api/ops/teachers", 7L, 1, 200, true),
                Arguments.of("讲师访问讲师接口", "/api/teacher/homework", 7L, 3, 200, true),
                Arguments.of("客服访问客服接口", "/api/service/tickets", 7L, 5, 200, true),
                Arguments.of("超管访问超管接口", "/api/admin/orders", 100L, 0, 200, true),
                Arguments.of("超管访问运营接口", "/api/ops/teachers", 100L, 0, 200, true)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("roleMatrix")
    @DisplayName("后台接口按角色前缀拦截")
    void 后台鉴权矩阵(String caseName, String uri, Long userId, Integer role,
                  int expectedStatus, boolean expectedPass) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        if (userId != null) {
            request.setAttribute(AuthInterceptor.ATTR_USER_ID, userId);
            request.setAttribute(AuthInterceptor.ATTR_USER_ROLE, role);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean pass = this.interceptor.preHandle(request, response, new Object());

        assertThat(pass).isEqualTo(expectedPass);
        assertThat(response.getStatus()).isEqualTo(expectedStatus);
        if (!expectedPass) {
            // 响应体里的业务 code 必须与 HTTP 状态码一致，否则前端与冒烟脚本无法判断
            JsonNode body = this.objectMapper.readTree(response.getContentAsString());
            assertThat(body.get("code").asInt()).isEqualTo(expectedStatus);
        }
    }
}
