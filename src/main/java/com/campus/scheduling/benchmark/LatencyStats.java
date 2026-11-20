package com.campus.scheduling.benchmark;

import java.util.Collection;

/**
 * Latency summary in milliseconds, rounded to two decimals.
 */
public record LatencyStats(int count, double minMs, double meanMs, double p50Ms, double p95Ms,
                           double p99Ms, double maxMs) {

    private static final LatencyStats EMPTY = new LatencyStats(0, 0, 0, 0, 0, 0, 0);

    /**
     * @param nanos durations in nanoseconds, in any order
     */
    public static LatencyStats of(Collection<Long> nanos) {
        if (nanos.isEmpty()) {
            return EMPTY;
        }
        long[] sorted = nanos.stream().mapToLong(Long::longValue).sorted().toArray();
        int n = sorted.length;
        double sum = 0;
        for (long value : sorted) {
            sum += value;
        }
        return new LatencyStats(n, ms(sorted[0]), ms(sum / n), ms(percentile(sorted, 50)),
                ms(percentile(sorted, 95)), ms(percentile(sorted, 99)), ms(sorted[n - 1]));
    }

    /** Nearest-rank percentile: the smallest value with at least p percent of values at or below it. */
    private static long percentile(long[] sorted, int percent) {
        int index = (percent * sorted.length + 99) / 100 - 1;
        return sorted[Math.min(sorted.length - 1, Math.max(0, index))];
    }

    private static double ms(double nanos) {
        return Math.round(nanos / 1_000_000.0 * 100.0) / 100.0;
    }
}