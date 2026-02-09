package com.graduation.apialerting.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI/Swagger 配置
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
            .info(
                new Info()
                    .title("API 预警系统")
                    .description("一个订阅驱动的企业级 API 预警系统，支持自动发现 API、自动生成监控策略、自动告警和通知")
                    .version("0.0.1")
                    .contact(
                        new Contact()
                            .name("开发者")
                            .url("https://github.com")
                    )
                    .license(
                        new License()
                            .name("MIT")
                            .url("https://opensource.org/licenses/MIT")
                    )
            );
    }
}
