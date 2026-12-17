package com.campus.scheduling.engine.wt.dto;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.entity.User;

public record FacultyAccessResponse(Long id, String name, String email, Role assignedRole,
                                    Role effectiveRole, boolean approved, boolean active) {

    public static FacultyAccessResponse from(User user) {
        return new FacultyAccessResponse(user.getId(), user.getName(), user.getEmail(),
                user.getAssignedRole(), user.getRole(), user.isFacultyApproved(), user.isActive());
    }
}
