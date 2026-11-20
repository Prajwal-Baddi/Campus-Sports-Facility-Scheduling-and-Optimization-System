package com.campus.scheduling.common.enums;

/**
 * User roles used by E1 — Web Interaction &amp; Access Control Engine.
 */
public enum Role {
    STUDENT,
    FACULTY_STAFF,
    INSTITUTIONAL_ADMIN,
    SYSTEM_ADMIN;

    /**
     * @return the Spring Security authority string, e.g. {@code ROLE_STUDENT}
     */
    public String authority() {
        return "ROLE_" + name();
    }

    /**
     * @return true for roles that may use the {@code /api/v1/admin/**} endpoints
     */
    public boolean isAdmin() {
        return this == INSTITUTIONAL_ADMIN || this == SYSTEM_ADMIN;
    }

    /**
     * Only these roles may be requested through public registration.
     * Administrative roles can never be self-assigned.
     */
    public boolean isSelfRegistrable() {
        return this == STUDENT || this == FACULTY_STAFF;
    }
}