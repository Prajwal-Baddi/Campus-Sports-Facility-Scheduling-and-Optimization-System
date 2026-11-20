package com.campus.scheduling.engine.dbms.service;

import java.util.Locale;

/**
 * Database-specific helper: detects whether an integrity error involves a named constraint
 * by searching the exception cause chain. Constraint names are never returned to API clients.
 */
final class ConstraintViolations {

    private static final int MAX_DEPTH = 10;

    private ConstraintViolations() {
    }

    static boolean involves(Throwable error, String constraintName) {
        String needle = constraintName.toLowerCase(Locale.ROOT);
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }
}