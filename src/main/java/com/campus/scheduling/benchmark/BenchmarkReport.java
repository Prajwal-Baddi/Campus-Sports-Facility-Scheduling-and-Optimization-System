package com.campus.scheduling.benchmark;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Result of a benchmark run.
 *
 * @param runId                  short identifier of the run (part of the benchmark user emails)
 * @param concurrency            client threads used
 * @param submitted              requests sent
 * @param skippedUnknownFacility dataset rows skipped because no facility with that name exists
 * @param wallMillis             wall-clock duration of the request phase
 * @param requestsPerSecond      submitted requests divided by wall time
 * @param outcomes               number of requests per outcome
 * @param allAttempts            latency of every request
 * @param createdOnly            latency of requests that created a booking
 * @param retriedAttempts        E3 attempts retried after lock contention or version conflicts during the run
 * @param exhaustedOperations    E3 operations that gave up after the last retry during the run
 * @param overlapsFound          pairs of overlapping bookings among those created (must be 0)
 * @param cleanupEnabled         whether created bookings were cancelled afterwards
 * @param cleanedUp              bookings cancelled by the cleanup
 * @param cleanupFailures        bookings the cleanup could not cancel
 */
public record BenchmarkReport(
        String runId,
        int concurrency,
        int submitted,
        int skippedUnknownFacility,
        long wallMillis,
        double requestsPerSecond,
        Map<BenchmarkService.Outcome, Integer> outcomes,
        LatencyStats allAttempts,
        LatencyStats createdOnly,
        long retriedAttempts,
        long exhaustedOperations,
        int overlapsFound,
        boolean cleanupEnabled,
        int cleanedUp,
        int cleanupFailures) {

    public BenchmarkReport {
        outcomes = Map.copyOf(outcomes);
    }

    public boolean passed() {
        return overlapsFound == 0;
    }

    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append("Benchmark run ").append(runId).append('\n');
        text.append(String.format(Locale.ROOT, "  Requests sent:       %d (%d dataset rows skipped: unknown facility)%n",
                submitted, skippedUnknownFacility));
        text.append(String.format(Locale.ROOT, "  Concurrency:         %d threads%n", concurrency));
        text.append(String.format(Locale.ROOT, "  Wall time:           %d ms (%.1f requests/s)%n",
                wallMillis, requestsPerSecond));
        text.append("  Outcomes:            ").append(new TreeMap<>(outcomes)).append('\n');
        text.append(line("Latency, all requests", allAttempts));
        text.append(line("Latency, created   ", createdOnly));
        text.append(String.format(Locale.ROOT, "  E3 retries:          %d retried attempt(s), %d operation(s) gave up%n",
                retriedAttempts, exhaustedOperations));
        text.append(cleanupEnabled
                ? String.format(Locale.ROOT, "  Cleanup:             %d cancelled, %d failed%n", cleanedUp, cleanupFailures)
                : "  Cleanup:             disabled (benchmark bookings were left in place)\n");
        text.append(passed()
                ? "  RESULT: PASS - no overlapping confirmed bookings were created.\n"
                : "  RESULT: FAIL - " + overlapsFound + " overlapping pair(s) of bookings were created.\n");
        return text.toString();
    }

    private static String line(String label, LatencyStats stats) {
        return String.format(Locale.ROOT,
                "  %s: n=%d mean=%.2f p50=%.2f p95=%.2f p99=%.2f max=%.2f ms%n",
                label, stats.count(), stats.meanMs(), stats.p50Ms(), stats.p95Ms(), stats.p99Ms(), stats.maxMs());
    }
}