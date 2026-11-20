package com.campus.scheduling.engine.os.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private static RetryPolicy policy(int attempts, long initialMs, double multiplier, long maxMs) {
        return new RetryPolicy(new ConcurrencyProperties(attempts, initialMs, multiplier, maxMs, 5000));
    }

    @Test
    void allowsRetriesUntilTheAttemptLimit() {
        RetryPolicy policy = policy(3, 50, 2.0, 500);

        assertThat(policy.maxAttempts()).isEqualTo(3);
        assertThat(policy.hasAttemptsLeft(1)).isTrue();
        assertThat(policy.hasAttemptsLeft(2)).isTrue();
        assertThat(policy.hasAttemptsLeft(3)).isFalse();
    }

    @Test
    void aSingleAttemptDisablesRetrying() {
        assertThat(policy(1, 50, 2.0, 500).hasAttemptsLeft(1)).isFalse();
    }

    @Test
    void backoffGrowsExponentiallyWithJitterAndIsCapped() {
        RetryPolicy policy = policy(10, 50, 2.0, 500);
        long[] caps = {50, 100, 200, 400, 500, 500};

        for (int failedAttempt = 1; failedAttempt <= caps.length; failedAttempt++) {
            long cap = caps[failedAttempt - 1];
            for (int sample = 0; sample < 200; sample++) {
                assertThat(policy.backoffMillis(failedAttempt))
                        .as("attempt %d", failedAttempt)
                        .isBetween(cap / 2, cap);
            }
        }
    }

    @Test
    void zeroInitialBackoffMeansNoWaiting() {
        assertThat(policy(3, 0, 1.0, 0).backoffMillis(1)).isZero();
        assertThat(policy(3, 0, 1.0, 0).backoffMillis(5)).isZero();
    }

    @Test
    void rejectsInconsistentConfiguration() {
        assertThatThrownBy(() -> new ConcurrencyProperties(3, 50, 0.5, 500, 5000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConcurrencyProperties(3, 100, 2.0, 50, 5000))
                .isInstanceOf(IllegalArgumentException.class);
    }
}