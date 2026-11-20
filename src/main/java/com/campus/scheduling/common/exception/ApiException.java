package com.campus.scheduling.common.exception;

import java.util.List;

import com.campus.scheduling.common.response.ApiError;

/**
 * Base class for application exceptions that translate directly into an API error response.
 * Messages must be safe to show to clients.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiError.FieldViolation> violations;

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of(), null);
    }

    public ApiException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, List.of(), cause);
    }

    public ApiException(ErrorCode errorCode, String message,
                        List<ApiError.FieldViolation> violations, Throwable cause) {
        super(message != null ? message : errorCode.defaultMessage(), cause);
        this.errorCode = errorCode;
        this.violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<ApiError.FieldViolation> getViolations() {
        return violations;
    }
}