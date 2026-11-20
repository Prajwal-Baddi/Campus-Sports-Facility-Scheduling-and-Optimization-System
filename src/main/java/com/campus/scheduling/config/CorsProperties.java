package com.campus.scheduling.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * CORS settings bound from {@code app.cors.*}. The environment variable
 * {@code CORS_ALLOWED_ORIGINS} may contain a comma-separated list.
 *
 * @param allowedOrigins exact origins (scheme, host and port) allowed to call the API from a browser
 */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(@DefaultValue("http://localhost:3000") List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null
                ? List.of()
                : allowedOrigins.stream().map(String::trim).filter(origin -> !origin.isEmpty()).toList();
    }
}