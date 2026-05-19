package com.rmfbackend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI rmfBackendOpenApi() {
        return new OpenAPI().info(new Info()
            .title("RMF Backend API")
            .description("OpenRMF-연동 Spring Boot Backend (PICK-DROP Order MVP, v4.5)")
            .version("0.1.0-SNAPSHOT"));
    }
}
