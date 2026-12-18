package com.pharmasmart.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI at /swagger-ui.html (ADMIN only) documents the JSON endpoints under /api. */
@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI pharmaSmartApi() {
        return new OpenAPI().info(new Info().title("PharmaSmart API").version("1.0")
                .description("JSON endpoints used by the billing screen. Pages are rendered by Thymeleaf."));
    }
}
