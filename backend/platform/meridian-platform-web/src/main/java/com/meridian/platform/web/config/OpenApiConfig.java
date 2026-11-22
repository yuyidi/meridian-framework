package com.meridian.platform.web.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI meridianOpenApi() {
        return new OpenAPI().info(new Info()
            .title("Meridian Framework API")
            .description("Meridian enterprise framework API")
            .version("v0.1"));
    }
}
