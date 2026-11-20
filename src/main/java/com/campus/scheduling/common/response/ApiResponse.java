package com.campus.scheduling.common.response;

import java.time.Instant;

/**
 * Standard response envelope. Null fields are omitted from JSON
 * ({@code spring.jackson.default-property-inclusion: non_null}).
 *
 * @param success   true for successful responses
 * @param data      response payload; absent on failure
 * @param error     error details; absent on success
 * @param timestamp server time the response was created
 * @param <T>       payload type
 */
public record ApiResponse<T>(boolean success, T data, ApiError error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, null, Instant.now());
    }

    public static ApiResponse<Void> failure(ApiError error) {
        return new ApiResponse<>(false, null, error, Instant.now());
    }
}