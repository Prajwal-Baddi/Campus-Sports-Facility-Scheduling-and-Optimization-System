package com.campus.scheduling.engine.wt.security;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * JWT settings bound from {@code app.jwt.*}. The application refuses to start with a weak secret.
 *
 * @param secret            HMAC signing secret, at least 32 bytes (256 bits)
 * @param expirationMinutes token lifetime in minutes (1 to 1440)
 * @param issuer            value of the {@code iss} claim; tokens from other issuers are rejected
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        @DefaultValue("60") long expirationMinutes,
        @DefaultValue("campus-scheduling") String issuer) {

    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "app.jwt.secret (JWT_SECRET) must be set and at least " + MIN_SECRET_BYTES + " bytes long");
        }
        if (expirationMinutes < 1 || expirationMinutes > 1440) {
            throw new IllegalArgumentException("app.jwt.expiration-minutes must be between 1 and 1440");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("app.jwt.issuer must not be blank");
        }
    }

    /** Hides the secret from logs and debug output. */
    @Override
    public String toString() {
        return "JwtProperties[secret=****, expirationMinutes=" + expirationMinutes + ", issuer=" + issuer + "]";
    }
}