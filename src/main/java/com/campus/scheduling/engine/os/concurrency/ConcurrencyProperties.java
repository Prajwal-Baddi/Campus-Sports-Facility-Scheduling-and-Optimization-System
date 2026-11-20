package com.campus.scheduling.engine.os.concurrency;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * E3 settings bound from {@code app.concurrency.*}.
 *
 * @param maxRetryAttempts   total attempts per operation, including the first (1 disables retrying)
 * @param initialBackoffMs   delay before the first retry
 * @param backoffMultiplier  factor applied to the delay after each failed attempt (at least 1.0)
 * @param maxBackoffMs       upper bound for the delay between attempts
 * @param lockTimeoutMs      how long a transaction may wait for a row lock (PostgreSQL only);
 *                           0 disables the timeout
 */
@Validated
@ConfigurationProperties(prefix = "app.concurrency")
public record ConcurrencyProperties(
        @DefaultValue("3") @Min(1) @Max(10) int maxRetryAttempts,
        @DefaultValue("50") @Min(0) long initialBackoffMs,
        @DefaultValue("2.0") double backoffMultiplier,
        @DefaultValue("500") @Min(0) long maxBackoffMs,
        @DefaultValue("5000") @Min(0) long lockTimeoutMs) {

    public ConcurrencyProperties {
        if (backoffMultiplier < 1.0) {
            throw new IllegalArgumentException("app.concurrency.backoff-multiplier must be at least 1.0");
        }
        if (maxBackoffMs < initialBackoffMs) {
            throw new IllegalArgumentException(
                    "app.concurrency.max-backoff-ms must not be smaller than initial-backoff-ms");
        }
    }
}