package com.fy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HTTP 冒烟测试（门禁）：验证已部署实例的主链路，不启动 Spring 容器、不连数据库。
 *
 * 运行前提：服务已在 smoke.baseUrl 指定的地址启动。
 * 命令：mvn test -Dtest=SmokeIT -Dsmoke.baseUrl=http://localhost:8080
 *
 * 未配置 smoke.baseUrl（或环境变量 SMOKE_BASE_URL）时整类跳过，
 * 保证日常 mvn test 不依赖数据库与运行中的服务。
 */
class SmokeIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private static String baseUrl;

    private static String studentPhone;

    private static String studentPassword;

    @BeforeAll
    static void resolveConfig() {
        String url = System.getProperty("smoke.baseUrl");
        if (url == null || url.isBlank()) {
            url = System.getenv("SMOKE_BASE_URL");
        }
        Assumptions.assumeTrue(url != null && !url.isBlank(),
                "未配置 -Dsmoke.baseUrl 或环境变量 SMOKE_BASE_URL，跳过冒烟测试");

        baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        studentPhone = System.getProperty("smoke.student.phone", "13900000002");
        studentPassword = System.getProperty("smoke.student.password", "123456");
    }

    @Test
    @DisplayName("冒烟-01 未登录访问需要身份的接口返回 401")
    void 未登录访问受保护接口返回401() throws Exception {
        HttpResponse<String> response = this.get("/api/user/me", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(this.json(response).get("code").asInt()).isEqualTo(401);
    }

    @Test
    @DisplayName("冒烟-02 学员登录返回 token")
    void 学员登录成功() throws Exception {
        JsonNode body = this.login();

        assertThat(body.get("code").asInt()).isEqualTo(200);
        assertThat(body.at("/data/token").asText()).isNotBlank();
    }

    @Test
    @DisplayName("冒烟-03 学员 token 访问超管接口返回 403")
    void 学员越权访问超管接口返回403() throws Exception {
        String token = this.login().at("/data/token").asText();

        HttpResponse<String> response = this.get("/api/admin/orders?pageNum=1&pageSize=5", token);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(this.json(response).get("code").asInt()).isEqualTo(403);
    }

    @Test
    @DisplayName("冒烟-04 课程分页主链路可用")
    void 课程分页查询可用() throws Exception {
        HttpResponse<String> response = this.get("/api/course/page?pageNum=1&pageSize=5", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(this.json(response).get("code").asInt()).isEqualTo(200);
    }

    private JsonNode login() throws Exception {
        String form = "phone=" + this.studentPhone + "&password=" + this.studentPassword;
        HttpResponse<String> response = CLIENT.send(HttpRequest.newBuilder(URI.create(this.baseUrl + "/api/user/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .timeout(Duration.ofSeconds(10))
                .build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        return this.json(response);
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(this.baseUrl + path))
                .GET()
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response) throws Exception {
        return MAPPER.readTree(response.body());
    }
}
