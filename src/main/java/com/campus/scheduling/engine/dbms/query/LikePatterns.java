package com.campus.scheduling.engine.dbms.query;

import java.util.Locale;

/**
 * Helper for building case-insensitive "contains" patterns with user-supplied text.
 * Wildcard characters in the input are escaped, so users cannot inject patterns.
 */
public final class LikePatterns {

    /** Escape character to pass to {@code CriteriaBuilder.like(expression, pattern, escape)}. */
    public static final char ESCAPE = '\\';

    private LikePatterns() {
    }

    /**
     * @return a lower-cased pattern of the form {@code %text%} with wildcards in {@code raw} escaped
     */
    public static String contains(String raw) {
        String escaped = raw.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}