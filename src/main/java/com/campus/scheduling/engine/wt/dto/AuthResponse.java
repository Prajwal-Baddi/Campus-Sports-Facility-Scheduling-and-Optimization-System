package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;

/**
 * Successful login response. Send the token as {@code Authorization: Bearer <token>}.
 */
public record AuthResponse(String token, String tokenType, Instant expiresAt, UserResponse user) {

    public static AuthResponse bearer(String token, Instant expiresAt, UserResponse user) {
        return new AuthResponse(token, "Bearer", expiresAt, user);
    }
}