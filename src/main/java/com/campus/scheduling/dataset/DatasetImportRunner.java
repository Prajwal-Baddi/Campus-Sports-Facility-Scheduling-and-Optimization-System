package com.campus.scheduling.dataset;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Optional startup import of a dataset file. Does nothing unless {@code app.dataset-import.path} is set.
 */
@Component
public class DatasetImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportRunner.class);

    private final DatasetImportProperties properties;
    private final DatasetImportService importService;
    private final ConfigurableApplicationContext context;

    public DatasetImportRunner(DatasetImportProperties properties,
                               DatasetImportService importService,
                               ConfigurableApplicationContext context) {
        this.properties = properties;
        this.importService = importService;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        Path file = Path.of(properties.path());
        log.info("Dataset import requested: {} (dry run: {})", file.getFileName(), properties.dryRun());
        DatasetImportReport report = importService.importFile(file, properties.dryRun());
        log.info("\n{}", report.describe());

        if (properties.exitWhenDone()) {
            int exitCode = SpringApplication.exit(context, () -> 0);
            System.exit(exitCode);
        }
    }
}