package com.campus.scheduling.common.exception;

/**
 * Thrown when a record was modified concurrently by another request (optimistic locking failure
 * that is not, or is no longer, retried). Maps to HTTP 409.
 */
public class ConcurrentUpdateException extends ApiException {

    public ConcurrentUpdateException(Throwable cause) {
        super(ErrorCode.CONCURRENT_MODIFICATION, null, cause);
    }
}