package com.startupheroes_experimental.courier_tracking.security.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String SECURITY_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI courierTrackingOpenAPI() {

        return new OpenAPI().info(new Info()
                        .title("Courier Tracking API")
                        .version("1.0")
                        .description("REST API for courier location tracking, "
                                + "distance calculation and store visitation."
                        )
                ).components(new Components()
                        .addSecuritySchemes(
                                SECURITY_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Obtain an access token from "
                                                        + "POST /api/auth/login"
                                        )
                        )
                );
    }
}
