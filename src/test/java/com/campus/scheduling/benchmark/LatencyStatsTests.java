package com.campus.scheduling.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class LatencyStatsTest {

    private static long ms(long millis) {
        return millis * 1_000_000L;
    }

    @Test
    void anEmptyInputGivesZeros() {
        LatencyStats stats = LatencyStats.of(List.of());

        assertThat(stats.count()).isZero();
        assertThat(stats.maxMs()).isZero();
        assertThat(stats.p99Ms()).isZero();
    }

    @Test
    void aSingleValueIsEveryStatistic() {
        LatencyStats stats = LatencyStats.of(List.of(ms(5)));

        assertThat(stats.count()).isEqualTo(1);
        assertThat(stats.minMs()).isEqualTo(5.0);
        assertThat(stats.meanMs()).isEqualTo(5.0);
        assertThat(stats.p50Ms()).isEqualTo(5.0);
        assertThat(stats.p95Ms()).isEqualTo(5.0);
        assertThat(stats.p99Ms()).isEqualTo(5.0);
        assertThat(stats.maxMs()).isEqualTo(5.0);
    }

    @Test
    void usesNearestRankPercentilesOverOneToOneHundredMilliseconds() {
        List<Long> values = new ArrayList<>();
        for (long i = 1; i <= 100; i++) {
            values.add(ms(i));
        }
        Collections.shuffle(values, new java.util.Random(7));

        LatencyStats stats = LatencyStats.of(values);

        assertThat(stats.count()).isEqualTo(100);
        assertThat(stats.minMs()).isEqualTo(1.0);
        assertThat(stats.meanMs()).isEqualTo(50.5);
        assertThat(stats.p50Ms()).isEqualTo(50.0);
        assertThat(stats.p95Ms()).isEqualTo(95.0);
        assertThat(stats.p99Ms()).isEqualTo(99.0);
        assertThat(stats.maxMs()).isEqualTo(100.0);
    }

    @Test
    void smallUnsortedInputsAreSortedFirst() {
        LatencyStats stats = LatencyStats.of(List.of(ms(3), ms(1), ms(2)));

        assertThat(stats.minMs()).isEqualTo(1.0);
        assertThat(stats.meanMs()).isEqualTo(2.0);
        assertThat(stats.p50Ms()).isEqualTo(2.0);
        assertThat(stats.p95Ms()).isEqualTo(3.0);
        assertThat(stats.maxMs()).isEqualTo(3.0);
    }
}