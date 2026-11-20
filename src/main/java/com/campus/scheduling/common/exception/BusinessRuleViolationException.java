package com.campus.scheduling.common.exception;

/**
 * Thrown when a well-formed request violates a scheduling rule: outside operating hours,
 * duration limits, advance-booking window, facility under maintenance, and similar.
 * Maps to HTTP 422.
 */
public class BusinessRuleViolationException extends ApiException {

    public BusinessRuleViolationException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}