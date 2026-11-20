package com.campus.scheduling.common.exception;

/**
 * Thrown when a unique value (for example an email address or facility name) already exists.
 * Maps to HTTP 409.
 */
public class DuplicateResourceException extends ApiException {

    public DuplicateResourceException(String message) {
        super(ErrorCode.DUPLICATE_RESOURCE, message);
    }
}