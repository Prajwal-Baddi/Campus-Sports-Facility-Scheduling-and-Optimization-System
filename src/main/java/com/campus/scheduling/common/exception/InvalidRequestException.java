package com.campus.scheduling.common.exception;

import java.util.List;

import com.campus.scheduling.common.response.ApiError;

/**
 * Thrown when request data is invalid in a way bean validation cannot express
 * (for example, a cross-field or data-dependent check). Maps to HTTP 400.
 */
public class InvalidRequestException extends ApiException {

    public InvalidRequestException(String message) {
        super(ErrorCode.VALIDATION_ERROR, message);
    }

    public InvalidRequestException(String message, List<ApiError.FieldViolation> violations) {
        super(ErrorCode.VALIDATION_ERROR, message, violations, null);
    }
}
