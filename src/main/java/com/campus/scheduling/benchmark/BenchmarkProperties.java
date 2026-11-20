package com.campus.scheduling.benchmark;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Benchmark settings bound from {@code app.benchmark.*} (operator settings, never request input).
 *
 * @param datasetPath  CSV file whose demand is replayed; blank disables the benchmark
 * @param concurrency  number of parallel client threads (1 to 8, below the database pool size)
 * @param maxRequests  maximum number of requests replayed (1 to 5000)
 * @param cleanup      cancel the bookings the benchmark created once it has finished
 * @param shuffleSeed  seed of the request order, so runs are repeatable
 * @param exitWhenDone stop the application after the benchmark
 */
@ConfigurationProperties(prefix = "app.benchmark")
public record BenchmarkProperties(
        @DefaultValue("") String datasetPath,
        @DefaultValue("4") int concurrency,
        @DefaultValue("500") int maxRequests,
        @DefaultValue("true") boolean cleanup,
        @DefaultValue("1") long shuffleSeed,
        @DefaultValue("false") boolean exitWhenDone) {

    public static final int MAX_CONCURRENCY = 8;
    public static final int MAX_REQUESTS = 5000;

    public BenchmarkProperties {
        datasetPath = datasetPath == null ? "" : datasetPath.trim();
        if (concurrency < 1 || concurrency > MAX_CONCURRENCY) {
            throw new IllegalArgumentException(
                    "app.benchmark.concurrency must be between 1 and " + MAX_CONCURRENCY);
        }
        if (maxRequests < 1 || maxRequests > MAX_REQUESTS) {
            throw new IllegalArgumentException(
                    "app.benchmark.max-requests must be between 1 and " + MAX_REQUESTS);
        }
    }

    public boolean enabled() {
        return !datasetPath.isEmpty();
    }
}