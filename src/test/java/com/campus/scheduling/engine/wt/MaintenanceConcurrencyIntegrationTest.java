
package com.campus.scheduling.engine.wt;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.os.service.BookingWorkflowResult;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.wt.dto.CreateMaintenanceRequest;
import com.campus.scheduling.engine.wt.dto.MaintenanceResponse;
import com.campus.scheduling.engine.wt.service.AdminMaintenanceService;
import com.campus.scheduling.support.AbstractIntegrationTest;

class MaintenanceConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private BookingWorkflowService bookingWorkflowService;

    @Autowired
    private AdminMaintenanceService adminMaintenanceService;

    private record Outcome<T>(T value, Throwable error) {
        boolean succeeded() {
            return error == null;
        }
    }

    private <T> List<Outcome<T>> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);

        try {
            List<Future<Outcome<T>>> futures = new ArrayList<>();

            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();

                    try {
                        return new Outcome<>(task.call(), null);
                    } catch (Throwable ex) {
                        return new Outcome<>(null, ex);
                    }
                }));
            }

            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();

            List<Outcome<T>> outcomes = new ArrayList<>();
            for (Future<Outcome<T>> future : futures) {
                outcomes.add(future.get(120, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentMaintenanceAndBookingNeverLeaveAnUnreportedOverlap() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        User student = newUser(Role.STUDENT);
        User admin = newUser(Role.SYSTEM_ADMIN);

        LocalDate date = day(6);
        LocalTime bookingStart = LocalTime.of(10, 0);
        LocalTime bookingEnd = LocalTime.of(11, 0);

        SchedulingRequest bookingRequest = new SchedulingRequest(
                student.getId(),
                student.getRole(),
                court.getId(),
                date,
                bookingStart,
                bookingEnd,
                4,
                BookingCategory.STUDENT,
                null,
                false,
                null,
                null
        );

        CreateMaintenanceRequest maintenanceRequest = new CreateMaintenanceRequest(
                date.atTime(9, 0),
                date.atTime(12, 0),
                "Concurrent maintenance and booking test"
        );

        List<Callable<Object>> tasks = List.of(
                () -> bookingWorkflowService.createBooking(bookingRequest),
                () -> adminMaintenanceService.schedule(
                        court.getId(), maintenanceRequest, admin.getId())
        );

        List<Outcome<Object>> outcomes = runConcurrently(tasks);

        assertThat(outcomes).hasSize(2);

        long bookingSuccesses = outcomes.stream()
                .filter(o -> o.value() instanceof BookingWorkflowResult)
                .count();

        long maintenanceSuccesses = outcomes.stream()
                .filter(o -> o.value() instanceof MaintenanceResponse)
                .count();

        // Maintenance must always be scheduled successfully.
        assertThat(maintenanceSuccesses).isEqualTo(1);

        // Booking may succeed only if it acquired the facility lock first.
        assertThat(bookingSuccesses).isBetween(0L, 1L);

        long maintenanceCount = jdbcTemplate.queryForObject(
                "select count(*) from maintenance_periods where facility_id = ?",
                Long.class,
                court.getId()
        );

        assertThat(maintenanceCount).isEqualTo(1);

        long confirmedBookings = jdbcTemplate.queryForObject(
                """
                select count(*) from bookings
                where facility_id = ?
                  and booking_date = ?
                  and status = 'CONFIRMED'
                  and start_time < ?
                  and end_time > ?
                """,
                Long.class,
                court.getId(),
                date,
                bookingEnd,
                bookingStart
        );

        if (bookingSuccesses == 1) {
            // Booking won the lock race. Maintenance must report it.
            assertThat(confirmedBookings).isEqualTo(1);

            MaintenanceResponse response = outcomes.stream()
                    .map(Outcome::value)
                    .filter(MaintenanceResponse.class::isInstance)
                    .map(MaintenanceResponse.class::cast)
                    .findFirst()
                    .orElseThrow();

            assertThat(response.overlappingConfirmedBookingIds()).hasSize(1);
        } else {
            // Maintenance won the lock race. Booking must be rejected.
            assertThat(confirmedBookings).isZero();

            assertThat(outcomes.stream()
                    .filter(o -> o.error() != null)
                    .map(Outcome::error))
                    .anySatisfy(error -> assertThat(error)
                            .isInstanceOfAny(
                                    BookingConflictException.class,
                                    BusinessRuleViolationException.class));
        }
    }
}
