package com.campus.scheduling.engine.daa.model;

import java.util.List;

import com.campus.scheduling.common.response.ApiError.FieldViolation;

/**
 * Outcome of request analysis (E2 module 1).
 *
 * @param interval       the requested interval, or {@code null} if start/end are missing or inverted
 * @param invalidFields  malformed or missing fields (HTTP 400)
 * @param ruleViolations scheduling-rule violations such as duration limits or past times (HTTP 422)
 */
public record RequestAnalysis(
        TimeInterval interval,
        List<FieldViolation> invalidFields,
        List<String> ruleViolations) {

    public RequestAnalysis {
        invalidFields = List.copyOf(invalidFields);
        ruleViolations = List.copyOf(ruleViolations);
    }

    /** @return true if every required field is present and well-formed */
    public boolean isWellFormed() {
        return invalidFields.isEmpty();
    }

    /** @return true if the request is well-formed and breaks no scheduling rule */
    public boolean isValid() {
        return invalidFields.isEmpty() && ruleViolations.isEmpty();
    }

    public long durationMinutes() {
        return interval == null ? 0 : interval.durationMinutes();
    }
}