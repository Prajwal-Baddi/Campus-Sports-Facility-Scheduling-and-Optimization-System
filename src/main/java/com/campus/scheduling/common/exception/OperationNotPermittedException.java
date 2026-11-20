package com.campus.scheduling.common.exception;

/**
 * Thrown by services when the authenticated user is not allowed to perform an operation
 * on a specific record: not the booking owner, role not allowed to use a category,
 * priority-override policy denied, and similar. Maps to HTTP 403.
 */
public class OperationNotPermittedException extends ApiException {

    public OperationNotPermittedException(String message) {
        super(ErrorCode.ACCESS_DENIED, message);
    }
}