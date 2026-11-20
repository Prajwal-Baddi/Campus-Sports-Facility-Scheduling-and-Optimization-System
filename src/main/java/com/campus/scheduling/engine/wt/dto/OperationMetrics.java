package com.campus.scheduling.engine.wt.dto;

/**
 * Metrics of one operation on this application instance since it started.
 *
 * @param operation       operation name, for example {@code booking.create}
 * @param succeeded       executions that committed
 * @param failed          executions that ended with a permanent failure (validation error, booking conflict, ...)
 * @param retriedAttempts attempts that failed with lock contention or a version conflict and were retried
 * @param exhausted       executions that gave up after the last retry
 * @param executions      executions timed (all outcomes)
 * @param meanMillis      mean duration, including retries and backoff
 * @param maxMillis       longest duration
 * @param totalMillis     total time spent
 */
public record OperationMetrics(
        String operation,
        long succeeded,
        long failed,
        long retriedAttempts,
        long exhausted,
        long executions,
        double meanMillis,
        double maxMillis,
        double totalMillis) {
}