package com.fy.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI（Swagger）文档配置
 * 定义文档标题、描述、版本等基本信息
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("副业培训平台 API")
                        .description("副业培训平台（fy-backend）后端接口文档，包含课程、交易、学习、考试、互动、营销等模块")
                        .version("1.0.0"));
    }
}
