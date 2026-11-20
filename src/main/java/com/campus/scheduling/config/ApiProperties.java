package com.campus.scheduling.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Pagination limits bound from {@code app.api.*}.
 *
 * @param defaultPageSize page size used when the client does not send one
 * @param maxPageSize     upper bound for the page size; larger requests are clamped to it
 */
@ConfigurationProperties(prefix = "app.api")
public record ApiProperties(
        @DefaultValue("20") int defaultPageSize,
        @DefaultValue("100") int maxPageSize) {

    public ApiProperties {
        if (maxPageSize < 1) {
            throw new IllegalArgumentException("app.api.max-page-size must be at least 1");
        }
        if (defaultPageSize < 1 || defaultPageSize > maxPageSize) {
            throw new IllegalArgumentException(
                    "app.api.default-page-size must be between 1 and app.api.max-page-size");
        }
    }
}