# Swagger / OpenAPI 接口文档使用说明

> 适用版本：`fy-backend`，Spring Boot 3.3.5 + springdoc-openapi 2.6.0

## 一、访问地址

启动后端后，浏览器打开：

| 地址 | 用途 |
|---|---|
| <http://localhost:8080/swagger-ui.html> | Swagger UI，可展开接口、填参数、直接发请求 |
| <http://localhost:8080/v3/api-docs> | OpenAPI JSON，供 Apifox / Postman 等工具导入 |

## 二、依赖与配置

### 2.1 依赖

`pom.xml` 中引入 springdoc 对 Spring Boot 3 的实现：

```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.6.0</version>
</dependency>
```

`springfox` 已停止维护且不支持 Spring Boot 3，本项目不使用；`springdoc` 为自动配置，引入依赖即生效，无需 `@EnableSwagger2`。

### 2.2 配置项

`application.yml`：

```yaml
springdoc:
  swagger-ui:
    path: /swagger-ui.html        # UI 访问路径
    tags-sorter: alpha            # 分组按字母排序
    operations-sorter: alpha      # 接口按字母排序
  api-docs:
    path: /v3/api-docs            # OpenAPI JSON 路径
```

### 2.3 文档基本信息

`com.fy.config.OpenApiConfig` 定义文档标题、描述与版本：

```java
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("副业培训平台 API")
                        .description("副业培训平台（fy-backend）后端接口文档")
                        .version("1.0.0"));
    }
}
```

不写这个类也能用，只是标题为默认值。

## 三、常用注解

注解来自 `io.swagger.v3.oas.annotations.*`。不写注解也能生成接口列表，写注解是为了让文档可读。

| 注解 | 位置 | 作用 |
|---|---|---|
| `@Tag` | Controller 类 | 分组名称与描述 |
| `@Operation` | 方法 | `summary` 短标题、`description` 详细说明 |
| `@Parameter` | 方法参数 | 参数中文说明，紧挨 `@RequestParam` / `@PathVariable` |
| `@Schema` | 实体字段 | 字段中文说明 |
| `@ApiResponse` | 方法 | 不同响应状态码的含义 |

项目中的实际写法（`TradeController`）：

```java
@Tag(name = "交易模块", description = "下单、支付、订单查询")
@RestController
@RequestMapping("/api/trade")
public class TradeController {

    @Operation(summary = "下单", description = "生成订单（支持优惠券抵扣），返回订单信息")
    @PostMapping("/order")
    public Result<TradeOrder> createOrder(
            @Parameter(description = "课程ID") @RequestParam Long courseId,
            @Parameter(description = "优惠券ID（用户券，可不传）") @RequestParam(required = false) Long userCouponId) {
        return Result.success(tradeService.createOrder(UserContext.requireUserId(), courseId, userCouponId));
    }
}
```

下单人身份不做为参数暴露，统一由 JWT 解析；Swagger 中同样如此。

## 四、带鉴权接口的调试

所有需要登录的接口通过请求头 `Authorization: Bearer <token>` 传递身份。在 Swagger UI 中调试分两步：

1. 先调用登录接口（如 `POST /api/user/login`）拿到 `data.token`；
2. 在接口的 `Authorization` 请求头中填入 `Bearer <token>` 后执行。

如需在 UI 右上角出现统一的「Authorize」按钮，可在 `OpenApiConfig` 中声明 Bearer 方案：

```java
@Bean
public OpenAPI openAPI() {
    return new OpenAPI()
            .info(new Info().title("副业培训平台 API").version("1.0.0"))
            .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
            .components(new Components().addSecuritySchemes("bearerAuth",
                    new SecurityScheme()
                            .type(SecurityScheme.Type.HTTP)
                            .scheme("bearer")
                            .bearerFormat("JWT")));
}
```

当前项目未启用该配置，不影响通过手动填写请求头调试。

## 五、常见问题

| 现象 | 原因与处理 |
|---|---|
| 访问 `/swagger-ui.html` 404 或白屏 | 确认依赖带 `-ui` 后缀；`/v3/api-docs` 能打开说明文档已生成，只是 UI 缺失 |
| 字段在文档里看不到 | `application.yml` 配置了 `jackson.default-property-inclusion: non_null`，值为 `null` 的字段不返回 |
| 需要登录的接口返回 401 | 未携带 `Authorization: Bearer <token>`，或 token 已过期 |
| 越权接口返回 403 | 当前账号角色不满足路径权限，如 `/api/admin/**` 仅超级管理员可访问 |
| 想按模块拆分多份文档 | 使用 `springdoc.group-configs`，每个 group 通过 `packagesToScan` 指定扫描包 |
