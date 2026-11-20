package com.campus.scheduling.common.exception;

/**
 * Thrown on a failed login. The message is intentionally generic so responses do not reveal
 * whether an email exists or an account is disabled. Maps to HTTP 401.
 */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(ErrorCode.INVALID_CREDENTIALS, null);
    }
}