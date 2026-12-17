package com.campus.scheduling.common.enums;

/**
 * Actions recorded in the audit log. Adding a constant requires a Flyway migration that updates
 * the {@code ck_audit_logs_action} constraint.
 */
public enum AuditAction {
    USER_REGISTERED,
    FACULTY_ACCESS_CHANGED,
    FACILITY_CREATED,
    FACILITY_UPDATED,
    MAINTENANCE_SCHEDULED,
    BOOKING_CREATED,
    BOOKING_CANCELLED,
    BOOKING_RESCHEDULED,
    BOOKING_DISPLACED,
    BOOKING_REJECTED,
    PRIORITY_OVERRIDE,
    ALLOCATION_DECISION
}