package com.campus.scheduling.engine.os;

import static org.assertj.core.api.Assertions.assertThat;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.InvalidStateTransitionException;
import com.campus.scheduling.engine.daa.algorithm.IntervalConflictDetector;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.os.service.BookingWorkflowResult;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.os.service.CancelBookingCommand;
import com.campus.scheduling.engine.os.service.RescheduleBookingCommand;
import com.campus.scheduling.support.AbstractIntegrationTest;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private BookingWorkflowService workflow;

    private record Outcome<T>(T value, Throwable error) {
        boolean succeeded() {
            return error == null;
        }
    }

    /** Runs all tasks at the same instant and collects every result or failure. */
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

    private static <T> long successes(List<Outcome<T>> outcomes) {
        return outcomes.stream().filter(Outcome::succeeded).count();
    }

    private static <T> List<Throwable> failures(List<Outcome<T>> outcomes) {
        return outcomes.stream().filter(o -> !o.succeeded()).map(Outcome::error).toList();
    }

    private long confirmedCount(Facility facility) {
        return jdbcTemplate.queryForObject(
                "select count(*) from bookings where facility_id = ? and status = 'CONFIRMED'",
                Long.class, facility.getId());
    }

    private void assertNoOverlaps(Facility facility, LocalDate date) {
        List<BookingSlot> slots = bookingDataService.findActiveSlots(facility.getId(), date);
        for (int a = 0; a < slots.size(); a++) {
            for (int b = a + 1; b < slots.size(); b++) {
                assertThat(IntervalConflictDetector.overlaps(
                        IntervalConflictDetector.intervalOf(slots.get(a)),
                        IntervalConflictDetector.intervalOf(slots.get(b))))
                        .as("confirmed bookings %s and %s overlap", slots.get(a), slots.get(b)).isFalse();
            }
        }
    }

    private User newStudent() {
        return newUser(Role.STUDENT);
    }

    // ------------------------------------------------------------------ create

    @Test
    void identicalRequestsConfirmOneAndWaitlistTheRest() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(6);
        List<Callable<BookingWorkflowResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            User user = newStudent();
            tasks.add(() -> workflow.createBooking(
                    requestFor(user, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT)));
        }

        List<Outcome<BookingWorkflowResult>> outcomes = runConcurrently(tasks);

        assertThat(failures(outcomes)).isEmpty();
        assertThat(outcomes).filteredOn(o -> o.value().booking().status().name().equals("WAITLISTED"))
                .hasSize(7);
        assertThat(confirmedCount(court)).isEqualTo(1);
    }

    @Test
    void partiallyOverlappingRequestsNeverBothConfirm() throws Exception {
        // The unique slot constraint cannot see these overlaps; only the facility lock prevents them.
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(6);
        List<Callable<BookingWorkflowResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            User user = newStudent();
            LocalTime start = LocalTime.of(10, 0).plusMinutes(30L * i);
            tasks.add(() -> workflow.createBooking(requestFor(user, court, date, start.toString(),
                    start.plusMinutes(60).toString(), 4, BookingCategory.STUDENT)));
        }

        List<Outcome<BookingWorkflowResult>> outcomes = runConcurrently(tasks);

        assertThat(failures(outcomes)).isEmpty();
        long confirmed = outcomes.stream()
                .filter(o -> o.value().booking().status().name().equals("CONFIRMED")).count();
        assertThat(confirmed).isBetween(1L, 4L);
        assertThat(confirmedCount(court)).isEqualTo(confirmed);
        assertNoOverlaps(court, date);
    }

    @Test
    void bookingsOnDifferentFacilitiesProceedIndependently() throws Exception {
        LocalDate date = day(6);
        List<Callable<BookingWorkflowResult>> tasks = new ArrayList<>();
        List<Facility> courts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Facility court = newFacility(SportType.BADMINTON, 10);
            courts.add(court);
            User user = newStudent();
            tasks.add(() -> workflow.createBooking(
                    requestFor(user, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT)));
        }

        List<Outcome<BookingWorkflowResult>> outcomes = runConcurrently(tasks);

        assertThat(failures(outcomes)).isEmpty();
        courts.forEach(court -> assertThat(confirmedCount(court)).isEqualTo(1));
    }

    // ------------------------------------------------------------------ reschedule and cancel

    @Test
    void onlyOneOfSeveralReschedulesIntoTheSameSlotWins() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(6);
        List<Callable<Object>> tasks = new ArrayList<>();
        String[] starts = {"08:00", "09:00", "10:00", "11:00"};
        for (String start : starts) {
            User user = newStudent();
            String end = LocalTime.parse(start).plusMinutes(60).toString();
            long id = workflow.createBooking(
                    requestFor(user, court, date, start, end, 4, BookingCategory.STUDENT)).booking().id();
            tasks.add(() -> workflow.rescheduleBooking(new RescheduleBookingCommand(id, user.getId(), user.getRole(),
                    date, LocalTime.of(15, 0), LocalTime.of(16, 0), null)));
        }

        List<Outcome<Object>> outcomes = runConcurrently(tasks);

        assertThat(successes(outcomes)).isEqualTo(1);
        assertThat(failures(outcomes)).hasSize(3).allSatisfy(error -> assertThat(error)
                .isInstanceOf(BookingConflictException.class));
        assertThat(confirmedCount(court)).isEqualTo(4);
        assertNoOverlaps(court, date);
    }

    @Test
    void onlyOneCancellationOfTheSameBookingSucceeds() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        User owner = newStudent();
        long id = workflow.createBooking(
                requestFor(owner, court, day(6), "10:00", "11:00", 4, BookingCategory.STUDENT)).booking().id();
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> workflow.cancelBooking(
                    new CancelBookingCommand(id, owner.getId(), owner.getRole(), "race")));
        }

        List<Outcome<Object>> outcomes = runConcurrently(tasks);

        assertThat(successes(outcomes)).isEqualTo(1);
        assertThat(failures(outcomes)).hasSize(4).allSatisfy(error -> assertThat(error)
                .isInstanceOf(InvalidStateTransitionException.class));
        assertThat(jdbcTemplate.queryForObject("select status from bookings where id = ?", String.class, id))
                .isEqualTo("CANCELLED");
        assertThat(confirmedCount(court)).isZero();
    }

    // ------------------------------------------------------------------ overrides

    @Test
    void competingOverridesDisplaceTheVictimExactlyOnce() throws Exception {
        Facility ground = newFacility(SportType.FOOTBALL, 20);
        LocalDate date = day(6);
        User student = newStudent();
        long victimId = workflow.createBooking(
                requestFor(student, ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT)).booking().id();

        List<Callable<BookingWorkflowResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            User admin = newUser(Role.SYSTEM_ADMIN);
            tasks.add(() -> workflow.createBooking(new com.campus.scheduling.engine.daa.model.SchedulingRequest(
                    admin.getId(), admin.getRole(), ground.getId(), date, LocalTime.of(10, 0), LocalTime.of(11, 0),
                    15, BookingCategory.INSTITUTIONAL_EVENT, null, true,
                    "Annual sports day for the whole campus", null)));
        }

        List<Outcome<BookingWorkflowResult>> outcomes = runConcurrently(tasks);

        assertThat(successes(outcomes)).isEqualTo(1);
        assertThat(failures(outcomes)).hasSize(2).allSatisfy(error -> assertThat(error)
                .isInstanceOf(BookingConflictException.class));
        assertThat(jdbcTemplate.queryForObject("select status from bookings where id = ?", String.class, victimId))
                .isEqualTo("DISPLACED");
        assertThat(confirmedCount(ground)).isEqualTo(1);
        assertNoOverlaps(ground, date);
    }
}