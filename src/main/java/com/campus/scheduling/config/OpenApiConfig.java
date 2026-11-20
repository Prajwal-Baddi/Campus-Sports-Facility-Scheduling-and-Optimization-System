package com.campus.scheduling.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * OpenAPI / Swagger metadata. Obtain a token from {@code POST /api/v1/auth/login}, then use the
 * "Authorize" button in Swagger UI.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI campusSchedulingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Campus Sports Facility Scheduling and Optimization System API")
                        .version("v1")
                        .description("Booking and scheduling of campus sports facilities. "
                                + "One application with four logical engines: "
                                + "E1 Web Interaction & Access Control, E2 Resource Allocation and Optimization, "
                                + "E3 Concurrency and Resource Management, "
                                + "E4 Scheduling Data and Transaction Management."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}