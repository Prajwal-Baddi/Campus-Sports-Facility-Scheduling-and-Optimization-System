package com.campus.scheduling.dataset;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Dataset import settings bound from {@code app.dataset-import.*}. These are operator settings
 * (command line or environment), never request input.
 *
 * @param path         CSV file to import; blank disables the importer
 * @param dryRun       perform the whole import, then roll it back
 * @param exitWhenDone stop the application after the import finishes
 */
@ConfigurationProperties(prefix = "app.dataset-import")
public record DatasetImportProperties(
        @DefaultValue("") String path,
        @DefaultValue("false") boolean dryRun,
        @DefaultValue("false") boolean exitWhenDone) {

    public DatasetImportProperties {
        path = path == null ? "" : path.trim();
    }

    public boolean enabled() {
        return !path.isEmpty();
    }
}