package com.campus.scheduling.engine.os;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.ConcurrentUpdateException;
import com.campus.scheduling.common.exception.ResourceBusyException;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.os.concurrency.BookingConsistencyChecker;
import com.campus.scheduling.engine.os.concurrency.BookingLockService;
import com.campus.scheduling.engine.os.concurrency.RetryPolicy;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.os.service.CancelBookingCommand;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;
import com.campus.scheduling.support.AbstractIntegrationTest;

class DatabaseGuaranteesIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TransactionalExecutor executor;
    @Autowired
    private RetryPolicy retryPolicy;
    @Autowired
    private BookingLockService lockService;
    @Autowired
    private BookingConsistencyChecker consistencyChecker;
    @Autowired
    private BookingWorkflowService workflow;
    @Autowired
    private PlatformTransactionManager transactionManager;

    /** Inserts a CONFIRMED booking directly, bypassing E2 and E3 (to test the database itself). */
    private Booking insertConfirmed(User user, Facility facility, LocalDate date, String start, String end) {
        return executor.execute("it.insert", () -> bookingDataService.save(new Booking(
                userDataService.getById(user.getId()), facilityDataService.getById(facility.getId()),
                date, LocalTime.parse(start), LocalTime.parse(end), 4, BookingCategory.STUDENT, 10, "IT", null)));
    }

    private long confirmedCount(Facility facility) {
        return jdbcTemplate.queryForObject(
                "select count(*) from bookings where facility_id = ? and status = 'CONFIRMED'",
                Long.class, facility.getId());
    }

    // ------------------------------------------------------------------ slot constraint

    @Test
    void theDatabaseRejectsTwoConfirmedBookingsWithTheSameStart() {
        User user = newUser(Role.STUDENT);
        Facility court = newFacility(SportType.BADMINTON, 10);
        insertConfirmed(user, court, day(3), "10:00", "11:00");

        assertThatThrownBy(() -> insertConfirmed(user, court, day(3), "10:00", "12:00"))
                .isInstanceOf(BookingConflictException.class);
        assertThat(confirmedCount(court)).isEqualTo(1);
    }

    @Test
    void partialOverlapsAreNotCaughtByTheConstraintAloneWhichIsWhyTheFacilityLockExists() {
        User user = newUser(Role.STUDENT);
        Facility court = newFacility(SportType.BADMINTON, 10);
        insertConfirmed(user, court, day(3), "10:00", "11:00");

        insertConfirmed(user, court, day(3), "10:30", "11:30");

        assertThat(confirmedCount(court)).isEqualTo(2);
        // The overlap query still sees it, and the workflow would have refused the second booking.
        assertThat(bookingDataService.hasConflict(court.getId(), day(3),
                LocalTime.of(10, 15), LocalTime.of(10, 45), null)).isTrue();
    }

    @Test
    void aCancelledBookingReleasesItsSlotKey() {
        User owner = newUser(Role.STUDENT);
        Facility court = newFacility(SportType.BADMINTON, 10);
        Booking first = insertConfirmed(owner, court, day(3), "10:00", "11:00");

        workflow.cancelBooking(new CancelBookingCommand(first.getId(), owner.getId(), owner.getRole(), null));

        insertConfirmed(owner, court, day(3), "10:00", "11:00");
        assertThat(confirmedCount(court)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ rollback

    @Test
    void aFailureRollsBackEverythingTheAttemptDid() {
        User user = newUser(Role.STUDENT);
        Facility court = newFacility(SportType.BADMINTON, 10);

        assertThatThrownBy(() -> executor.run("it.rollback", () -> {
            bookingDataService.save(new Booking(userDataService.getById(user.getId()),
                    facilityDataService.getById(court.getId()), day(3), LocalTime.of(10, 0), LocalTime.of(11, 0),
                    4, BookingCategory.STUDENT, 10, "IT", null));
            throw new BusinessRuleViolationException("boom");
        })).isInstanceOf(BusinessRuleViolationException.class);

        assertThat(confirmedCount(court)).isZero();
    }

    // ------------------------------------------------------------------ retry

    @Test
    void lockContentionIsRetriedUntilItSucceeds() {
        AtomicInteger attempts = new AtomicInteger();

        String result = executor.execute("it.retry", () -> {
            if (attempts.incrementAndGet() < retryPolicy.maxAttempts()) {
                throw new CannotAcquireLockException("simulated lock timeout");
            }
            return "done";
        });

        assertThat(result).isEqualTo("done");
        assertThat(attempts.get()).isEqualTo(retryPolicy.maxAttempts());
    }

    @Test
    void persistentLockContentionBecomesServiceUnavailableAfterTheLastAttempt() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> executor.run("it.exhaust", () -> {
            attempts.incrementAndGet();
            throw new CannotAcquireLockException("always busy");
        })).isInstanceOf(ResourceBusyException.class);

        assertThat(attempts.get()).isEqualTo(retryPolicy.maxAttempts());
    }

    @Test
    void persistentVersionConflictsBecomeAConflictAfterTheLastAttempt() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> executor.run("it.version", () -> {
            attempts.incrementAndGet();
            throw new ObjectOptimisticLockingFailureException(Booking.class, 1L);
        })).isInstanceOf(ConcurrentUpdateException.class);

        assertThat(attempts.get()).isEqualTo(retryPolicy.maxAttempts());
    }

    @Test
    void permanentFailuresAreNeverRetried() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> executor.run("it.permanent", () -> {
            attempts.incrementAndGet();
            throw new BookingConflictException();
        })).isInstanceOf(BookingConflictException.class);

        assertThat(attempts.get()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ transaction and lock rules

    @Test
    void theExecutorRefusesToRunInsideAnExistingTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> template.executeWithoutResult(status -> executor.run("it.nested", () -> { })))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not be called inside an existing transaction");
    }

    @Test
    void locksCannotBeTakenOutsideATransaction() {
        Facility court = newFacility(SportType.BADMINTON, 10);

        assertThatThrownBy(() -> lockService.lockFacility(court.getId()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void facilityLocksMustBeTakenInAscendingIdOrder() {
        Facility first = newFacility(SportType.BADMINTON, 10);
        Facility second = newFacility(SportType.BADMINTON, 10);
        assertThat(first.getId()).isLessThan(second.getId());

        assertThatThrownBy(() -> executor.run("it.order", () -> {
            lockService.lockFacility(second.getId());
            lockService.lockFacility(first.getId());
        })).isInstanceOf(IllegalStateException.class).hasMessageContaining("Lock order violation");

        executor.run("it.order.ok", () -> lockService.lockFacilities(java.util.List.of(second.getId(), first.getId())));
    }

    @Test
    void aSlotCannotBeInspectedWithoutHoldingTheFacilityLock() {
        Facility court = newFacility(SportType.BADMINTON, 10);

        assertThatThrownBy(() -> executor.run("it.unlocked", () -> consistencyChecker.inspect(
                facilityDataService.getById(court.getId()), day(3), LocalTime.of(10, 0), LocalTime.of(11, 0), null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be locked");
    }
}