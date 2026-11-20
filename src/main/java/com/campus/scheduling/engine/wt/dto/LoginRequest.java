package com.campus.scheduling.engine.wt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Login request.
 */
public record LoginRequest(
        @NotBlank @Size(max = 255) String email,
        @NotBlank @Size(max = 128) String password) {

    /** Omits the password so it can never reach logs. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}