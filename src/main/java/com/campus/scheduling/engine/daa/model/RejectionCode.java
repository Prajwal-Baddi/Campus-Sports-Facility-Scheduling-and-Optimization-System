package com.campus.scheduling.engine.daa.model;

/**
 * Reasons a booking request is rejected (E2 module 7). Messages are safe to show to clients.
 */
public enum RejectionCode {
    INVALID_REQUEST("The request is not valid."),
    FACILITY_NOT_FOUND("The requested facility does not exist."),
    FACILITY_INACTIVE("The facility is not currently available for booking."),
    OUTSIDE_OPERATING_HOURS("The requested time is outside the facility's operating hours."),
    UNDER_MAINTENANCE("The facility is under maintenance during the requested time."),
    CAPACITY_EXCEEDED("The number of participants exceeds the facility capacity."),
    CATEGORY_NOT_PERMITTED("Your role is not permitted to book in this category."),
    SLOT_OCCUPIED("The requested time slot overlaps an existing confirmed booking."),
    COMPETING_REQUEST_PREFERRED("Another overlapping request was preferred by the allocation optimizer."),
    OVERRIDE_DISABLED("Priority overrides are currently disabled."),
    OVERRIDE_ROLE_NOT_ALLOWED("Your role is not permitted to request a priority override."),
    OVERRIDE_SCOPE_NOT_ALLOWED("Faculty overrides require the Faculty/Staff category and may displace only student bookings."),
    OVERRIDE_REASON_TOO_SHORT("A priority override requires a written justification."),
    OVERRIDE_PRIORITY_NOT_HIGHER("The request does not have a strictly higher priority than every conflicting booking."),
    OVERRIDE_TOO_MANY_BOOKINGS("The override would displace more bookings than the policy allows."),
    OVERRIDE_INSUFFICIENT_NOTICE("A conflicting booking starts too soon to be displaced.");

    private final String defaultMessage;

    RejectionCode(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}