package com.hafizadra.substrack.api.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Skema "Bearer JWT" untuk Swagger UI: memunculkan tombol Authorize. Endpoint yang
 * butuh login menandai dirinya dengan @SecurityRequirement(name = BEARER), sehingga
 * Swagger mengirim header Authorization hanya ke endpoint itu.
 */
@Configuration
@SecurityScheme(
    name = OpenApiConfig.BEARER,
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT",
    description = "Tempel accessToken dari POST /api/v1/auth/login (tanpa kata \"Bearer\").")
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";
}
