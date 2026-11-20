package com.campus.scheduling.engine.os.concurrency;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Component;

/**
 * Retry limits and backoff schedule for transient concurrency failures (E3).
 */
@Component
public class RetryPolicy {

    private final ConcurrencyProperties properties;

    public RetryPolicy(ConcurrencyProperties properties) {
        this.properties = properties;
    }

    public int maxAttempts() {
        return properties.maxRetryAttempts();
    }

    /**
     * @param attemptsMade number of attempts already made (at least 1)
     * @return true if another attempt is allowed
     */
    public boolean hasAttemptsLeft(int attemptsMade) {
        return attemptsMade < properties.maxRetryAttempts();
    }

    /**
     * Delay before the next attempt: {@code initial * multiplier^(failedAttempt-1)}, capped at the
     * maximum, then reduced by up to 50% random jitter.
     *
     * @param failedAttempt number of the attempt that just failed (1-based)
     */
    public long backoffMillis(int failedAttempt) {
        double exponential = properties.initialBackoffMs()
                * Math.pow(properties.backoffMultiplier(), Math.max(0, failedAttempt - 1));
        long capped = (long) Math.min(exponential, properties.maxBackoffMs());
        if (capped <= 1) {
            return capped;
        }
        long half = capped / 2;
        return half + ThreadLocalRandom.current().nextLong(capped - half + 1);
    }
}