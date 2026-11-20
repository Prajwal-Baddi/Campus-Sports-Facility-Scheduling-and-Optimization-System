package com.campus.scheduling.common.exception;

/**
 * Thrown when a database lock could not be acquired in time, or a deadlock persisted after all
 * retry attempts (E3). The failure is transient, so clients may retry. Maps to HTTP 503
 * with a {@code Retry-After} header.
 */
public class ResourceBusyException extends ApiException {

    public ResourceBusyException(Throwable cause) {
        super(ErrorCode.RESOURCE_BUSY, null, cause);
    }
}