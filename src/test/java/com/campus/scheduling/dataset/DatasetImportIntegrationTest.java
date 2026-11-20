package com.campus.scheduling.dataset;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.support.AbstractIntegrationTest;

class DatasetImportIntegrationTest extends AbstractIntegrationTest {

    private static final String HEADER = "booking_id,booking_date,day_of_week,month,hour,sport,duration_hours,"
            + "players,booking_type,payment_method,booking_status,weather,hourly_rate,total_amount,"
            + "customer_rating,resource_id,resource_name,start_time,end_time,";

    /**
     * Marker rows 1301-1312 of the real dataset, plus a cancelled, a no-show
     * and a midnight-ending row.
     */
    private static final List<String> ROWS = List.of(
            "1301,15-10-2025,Wednesday,October,10,Badminton,2,10,Students,Cash,Completed,Sunny,600,1200,4.5,BAD-01,Badminton Court 1,10:00,12:00,overlap_A_10_12",
            "1302,15-10-2025,Wednesday,October,11,Badminton,2,10,Faculty/Staff,Cash,Completed,Sunny,600,1200,4.5,BAD-01,Badminton Court 1,11:00,13:00,overlap_B_11_13",
            "1303,15-10-2025,Wednesday,October,12,Badminton,2,10,Institutional Events,Cash,Completed,Sunny,600,1200,4.5,BAD-01,Badminton Court 1,12:00,14:00,overlap_C_12_14",
            "1304,16-10-2025,Thursday,October,10,Basketball,6,10,Others,Cash,Completed,Sunny,1300,7800,4.5,BAS-01,Basketball Court 1,10:00,16:00,nested_A_10_16",
            "1305,16-10-2025,Thursday,October,12,Basketball,1,10,Institutional Events,Cash,Completed,Sunny,1300,1300,4.5,BAS-01,Basketball Court 1,12:00,13:00,nested_B_12_13",
            "1306,17-10-2025,Friday,October,15,Cricket,2,10,Students,Cash,Completed,Sunny,1500,3000,4.5,CRI-01,Cricket Ground 1,15:00,17:00,duplicate_A_15_17",
            "1307,17-10-2025,Friday,October,15,Cricket,2,10,Others,Cash,Completed,Sunny,1500,3000,4.5,CRI-01,Cricket Ground 1,15:00,17:00,duplicate_B_15_17",
            "1308,18-10-2025,Saturday,October,9,Football,1,10,Students,Cash,Completed,Sunny,1200,1200,4.5,FOO-01,Football Field 1,09:00,10:00,adjacent_A_09_10",
            "1309,18-10-2025,Saturday,October,10,Football,1,10,Faculty/Staff,Cash,Completed,Sunny,1200,1200,4.5,FOO-01,Football Field 1,10:00,11:00,adjacent_B_10_11",
            "1310,20-10-2025,Monday,October,17,Badminton,2,10,Institutional Events,Cash,Completed,Sunny,600,1200,4.5,BAD-02,Badminton Court 2,17:00,19:00,priority_conflict_A",
            "1311,20-10-2025,Monday,October,17,Badminton,2,10,Institutional Events,Cash,Completed,Sunny,600,1200,4.5,BAD-02,Badminton Court 2,17:00,19:00,priority_conflict_B",
            "1312,20-10-2025,Monday,October,17,Badminton,2,10,Faculty/Staff,Cash,Completed,Sunny,600,1200,4.5,BAD-02,Badminton Court 2,17:00,19:00,priority_conflict_C",
            "5,10-02-2025,Monday,February,16,Cricket,3,15,Students,UPI,Cancelled,Cloudy,1500,0,,CRI-03,Cricket Ground 3,16:00,19:00,",
            "20,05-03-2025,Wednesday,March,9,Badminton,1,6,Faculty/Staff,Cash,No-show,Rainy,600,600,,BAD-01,Badminton Court 1,09:00,10:00,",
            "31,01-06-2025,Sunday,June,22,Football,2,10,Others,Card,Completed,Sunny,1200,2400,4.0,FOO-01,Football Field 1,22:00,24:00:00,");

    @Autowired
    private DatasetImportService importService;

    private long importedCount() {
        return jdbcTemplate.queryForObject("select count(*) from bookings where policy_reference = ?",
                Long.class, DatasetImportService.POLICY_REFERENCE);
    }

    private boolean facilityExists(String name) {
        return jdbcTemplate.queryForObject("select count(*) from facilities where lower(name) = lower(?)",
                Long.class, name) > 0;
    }

    @Test
    @BeforeEach
    void cleanDatasetImportFixtures() {
        // Identify only facilities created by this dataset import.
        String facilityCondition = """
            name IN (
                'Basketball Court 1',
                'Cricket Ground 1',
                'Cricket Ground 3',
                'Football Field 1'
            )
            AND location = 'Not specified (imported dataset)'
            """;

        // Remove audit records referencing dataset-import owners or facilities.
        jdbcTemplate.update("""
            DELETE FROM audit_logs
            WHERE actor_id IN (
                SELECT id FROM users
                WHERE email LIKE 'dataset-import.%@import.invalid'
            )
            OR (
                entity_type = 'FACILITY'
                AND entity_id IN (
                    SELECT id FROM facilities WHERE
                    """ + facilityCondition + """
                )
            )
            """);

        // Remove imported bookings before deleting their referenced facilities/users.
        jdbcTemplate.update("""
            DELETE FROM bookings
            WHERE policy_reference = ?
            """, DatasetImportService.POLICY_REFERENCE);

        // Remove maintenance records, if any, for these test-created facilities.
        jdbcTemplate.update("""
            DELETE FROM maintenance_periods
            WHERE facility_id IN (
                SELECT id FROM facilities WHERE
                """ + facilityCondition + """
            )
            """);

        jdbcTemplate.update("""
            DELETE FROM facilities WHERE
            """ + facilityCondition);

        jdbcTemplate.update("""
            DELETE FROM users
            WHERE email LIKE 'dataset-import.%@import.invalid'
            """);
    }

    void dryRunThenImportThenReimport(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("dataset.csv");
        Files.writeString(file, HEADER + "\r\n" + String.join("\r\n", ROWS) + "\r\n");

        // 1. Dry run: everything is computed, nothing is kept.
        DatasetImportReport dry = importService.importFile(file, true);
        System.out.println(dry.describe());
        assertThat(dry.dryRun()).isTrue();
        assertThat(dry.importedBookings()).isEqualTo(14);
        assertThat(importedCount()).isZero();
        assertThat(facilityExists("Basketball Court 1")).isFalse();

        // 2. Real import.
        DatasetImportReport report = importService.importFile(file, false);
        assertThat(report.dryRun()).isFalse();
        assertThat(report.totalRecords()).isEqualTo(15);
        assertThat(report.importedBookings()).isEqualTo(14);
        assertThat(report.alreadyPresent()).isZero();
        assertThat(report.importedByStatus())
                .containsEntry(BookingStatus.COMPLETED, 12)
                .containsEntry(BookingStatus.CANCELLED, 1)
                .containsEntry(BookingStatus.NO_SHOW, 1);
        assertThat(report.skipped()).hasSize(1);
        assertThat(report.skipped().get(0).bookingId()).isEqualTo(31L);
        assertThat(report.skipped().get(0).reason()).contains("midnight");
        assertThat(report.facilitiesCreated()).containsExactlyInAnyOrder(
                "Basketball Court 1", "Cricket Ground 1", "Cricket Ground 3", "Football Field 1");
        // The seeded "Badminton Court 1" and "Badminton Court 2" are reused, not duplicated or changed.
        assertThat(report.facilitiesReused()).containsExactlyInAnyOrder("Badminton Court 1", "Badminton Court 2");
        assertThat(report.warnings()).anyMatch(warning -> warning.contains("Badminton Court 1"));
        assertThat(report.overlappingPairs()).isEqualTo(7);

        // 3. Imported history never holds a slot, and keeps its marker and owner rules.
        assertThat(importedCount()).isEqualTo(14);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from bookings where policy_reference = ? and status = 'CONFIRMED'",
                Long.class, DatasetImportService.POLICY_REFERENCE)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from bookings where policy_reference = ? and active_slot_start is not null",
                Long.class, DatasetImportService.POLICY_REFERENCE)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from bookings where purpose = 'Dataset booking #1301 (overlap_A_10_12)'",
                Long.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from users where email like 'dataset-import.%@import.invalid' and active = true",
                Long.class)).isZero();

        // 4. Re-importing is idempotent.
        DatasetImportReport again = importService.importFile(file, false);
        assertThat(again.importedBookings()).isZero();
        assertThat(again.alreadyPresent()).isEqualTo(14);
        assertThat(again.facilitiesCreated()).isEmpty();
        assertThat(importedCount()).isEqualTo(14);
    }
}
