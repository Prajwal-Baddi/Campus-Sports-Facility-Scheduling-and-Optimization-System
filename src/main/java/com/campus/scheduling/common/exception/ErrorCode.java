package com.campus.scheduling.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Stable API error codes with their HTTP status and default client-safe message.
 */
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "The request contains invalid data."),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "The request could not be read."),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have permission to perform this action."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested resource was not found."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "The HTTP method is not supported for this endpoint."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The request content type is not supported."),
    BOOKING_CONFLICT(HttpStatus.CONFLICT, "The requested time slot conflicts with an existing booking."),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "A resource with the same unique values already exists."),
    INVALID_STATE_TRANSITION(HttpStatus.CONFLICT, "The requested status change is not allowed."),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT,
            "The record was modified by another request. Please reload and try again."),
    DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT,
            "The operation conflicts with existing data and could not be completed."),
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_ENTITY, "The request violates a scheduling rule."),
    MAIL_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Verification email is temporarily unavailable."),
    RESOURCE_BUSY(HttpStatus.SERVICE_UNAVAILABLE,
            "The resource is temporarily busy. Please try again shortly."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}