package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.entity.User;

/**
 * User summary returned by the API.
 */
public record UserResponse(Long id, String name, String email, Role role, boolean active, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(),
                user.isActive(), user.getCreatedAt());
    }
}