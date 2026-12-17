package com.campus.scheduling.engine.wt.dto;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.validation.StrongPassword;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Public registration creates student accounts. The optional role accepts STUDENT for older clients.
 */
public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @StrongPassword String password,
        Role role) {

    /** Omits the password so it can never reach logs. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", role=" + role + "]";
    }
}