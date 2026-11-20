package com.campus.scheduling.dataset;

import java.util.List;
import java.util.Map;

import com.campus.scheduling.common.enums.BookingStatus;

/**
 * Result of a dataset import.
 *
 * @param dryRun             true if everything was rolled back
 * @param totalRecords       data records read from the file
 * @param importedBookings   bookings written (or that would be written, in a dry run)
 * @param alreadyPresent     records skipped because the booking was imported earlier
 * @param skipped            records that could not be imported, with reasons
 * @param facilitiesCreated  facilities created by the import
 * @param facilitiesReused   existing facilities that matched a dataset resource by name
 * @param warnings           notes the operator should read
 * @param importedByStatus   imported bookings per status
 * @param overlappingPairs   pairs of non-cancelled dataset bookings that overlap on one facility and date
 *                           (informational; imported history never blocks slots)
 */
public record DatasetImportReport(
        boolean dryRun,
        int totalRecords,
        int importedBookings,
        int alreadyPresent,
        List<DatasetRowParser.Problem> skipped,
        List<String> facilitiesCreated,
        List<String> facilitiesReused,
        List<String> warnings,
        Map<BookingStatus, Integer> importedByStatus,
        int overlappingPairs) {

    private static final int MAX_LISTED_PROBLEMS = 20;

    public DatasetImportReport {
        skipped = List.copyOf(skipped);
        facilitiesCreated = List.copyOf(facilitiesCreated);
        facilitiesReused = List.copyOf(facilitiesReused);
        warnings = List.copyOf(warnings);
        importedByStatus = Map.copyOf(importedByStatus);
    }

    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append("Dataset import ")
                .append(dryRun ? "(DRY RUN: everything was rolled back)" : "(committed)").append('\n');
        text.append("  Records read:        ").append(totalRecords).append('\n');
        text.append("  Bookings imported:   ").append(importedBookings).append(' ')
                .append(new java.util.TreeMap<>(importedByStatus)).append('\n');
        text.append("  Already present:     ").append(alreadyPresent).append('\n');
        text.append("  Skipped records:     ").append(skipped.size()).append('\n');
        text.append("  Facilities created:  ").append(facilitiesCreated.size()).append('\n');
        text.append("  Facilities reused:   ").append(facilitiesReused.size()).append(' ')
                .append(facilitiesReused).append('\n');
        text.append("  Overlapping pairs:   ").append(overlappingPairs)
                .append(" (non-cancelled dataset bookings; informational)").append('\n');
        for (String warning : warnings) {
            text.append("  WARNING: ").append(warning).append('\n');
        }
        int listed = Math.min(skipped.size(), MAX_LISTED_PROBLEMS);
        for (int i = 0; i < listed; i++) {
            DatasetRowParser.Problem problem = skipped.get(i);
            text.append("  Skipped record ").append(problem.recordNumber())
                    .append(" (booking ").append(problem.bookingId()).append("): ")
                    .append(problem.reason()).append('\n');
        }
        if (skipped.size() > listed) {
            text.append("  ... and ").append(skipped.size() - listed).append(" more skipped record(s)\n");
        }
        return text.toString();
    }
}