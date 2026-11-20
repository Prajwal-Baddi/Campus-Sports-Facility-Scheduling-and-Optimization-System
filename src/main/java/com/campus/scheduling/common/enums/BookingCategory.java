package com.campus.scheduling.common.enums;

/**
 * Category of a booking request. Priority weights per category are configured
 * under {@code app.scheduling.priority.category-weights}; the constant names
 * must match those configuration keys.
 */
public enum BookingCategory {
    STUDENT,
    FACULTY_STAFF,
    INSTITUTIONAL_EVENT,
    OTHERS
}