package com.campus.scheduling.engine.daa.model;

/**
 * A single reason why a request was not allocated.
 *
 * @param code    stable machine-readable code
 * @param message client-safe description
 */
public record RejectionReason(RejectionCode code, String message) {

    public static RejectionReason of(RejectionCode code) {
        return new RejectionReason(code, code.defaultMessage());
    }

    public static RejectionReason of(RejectionCode code, String message) {
        return new RejectionReason(code, message);
    }
}