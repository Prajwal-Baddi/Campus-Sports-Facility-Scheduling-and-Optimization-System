package com.campus.scheduling.common.response;

import java.util.List;

/**
 * Error details returned inside {@link ApiResponse} for failed requests.
 *
 * @param code       stable machine-readable error code (see {@code ErrorCode})
 * @param message    safe, human-readable description
 * @param path       request path that produced the error
 * @param violations per-field validation problems; {@code null} when not applicable
 */
public record ApiError(String code, String message, String path, List<FieldViolation> violations) {

    /**
     * A single invalid field or parameter.
     */
    public record FieldViolation(String field, String message) {
    }

    /**
     * Factory that normalizes an empty violation list to {@code null} so it is omitted from JSON.
     */
    public static ApiError of(String code, String message, String path, List<FieldViolation> violations) {
        List<FieldViolation> normalized =
                (violations == null || violations.isEmpty()) ? null : List.copyOf(violations);
        return new ApiError(code, message, path, normalized);
    }
}