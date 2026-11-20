package com.campus.scheduling.benchmark;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Optional startup benchmark. Does nothing unless {@code app.benchmark.dataset-path} is set.
 */
@Component
public class BenchmarkRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BenchmarkRunner.class);

    private final BenchmarkProperties properties;
    private final BenchmarkService benchmarkService;
    private final ConfigurableApplicationContext context;

    public BenchmarkRunner(BenchmarkProperties properties,
                           BenchmarkService benchmarkService,
                           ConfigurableApplicationContext context) {
        this.properties = properties;
        this.benchmarkService = benchmarkService;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        log.info("Benchmark requested: concurrency {}, up to {} request(s), cleanup {}",
                properties.concurrency(), properties.maxRequests(), properties.cleanup());
        BenchmarkReport report = benchmarkService.run(properties);
        log.info("\n{}", report.describe());

        if (properties.exitWhenDone()) {
            int exitCode = SpringApplication.exit(context, () -> report.passed() ? 0 : 2);
            System.exit(exitCode);
        }
    }
}