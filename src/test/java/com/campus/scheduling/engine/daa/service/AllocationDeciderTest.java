package com.campus.scheduling.engine.daa.service;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.booking;
import static com.campus.scheduling.support.TestData.clock;
import static com.campus.scheduling.support.TestData.facility;
import static com.campus.scheduling.support.TestData.overrideRequest;
import static com.campus.scheduling.support.TestData.properties;
import static com.campus.scheduling.support.TestData.request;
import static com.campus.scheduling.support.TestData.user;

class AllocationDeciderTest {

    private static final String REASON = "Annual sports day for the whole campus";

    private final AllocationDecider decider = new AllocationDecider(
            new PriorityPolicy(properties(), clock()), new FacilityCompatibilityChecker());

    private final Facility court = facility(1, "Badminton Court 1", SportType.BADMINTON, "Hall", 6, "06:00", "22:00");

    private static SlotInspection free() {
        return new SlotInspection(true, true, List.of(), List.of());
    }

    private static SlotInspection conflictWith(Booking... bookings) {
        return new SlotInspection(true, true, List.of(), List.of(bookings));
    }

    private Booking studentBooking(long id) {
        return booking(id, user(50 + id, Role.STUDENT), court, TOMORROW, "10:00", "11:00",
                BookingCategory.STUDENT, 10);
    }

    private static List<RejectionCode> codes(AllocationDecision decision) {
        return decision.rejectionReasons().stream().map(RejectionReason::code).toList();
    }

    @Test
    void allocatesAFreeSlot() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 4);

        AllocationDecision decision = decider.decide(request, court, free());

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.ALLOCATE);
        assertThat(decision.isAllocated()).isTrue();
        assertThat(decision.requiresOverride()).isFalse();
        assertThat(decision.requestWeight()).isEqualTo(10);
        assertThat(decision.policyReference()).isEqualTo("CATEGORY_WEIGHTS:STUDENT");
        assertThat(decision.displacedBookingIds()).isEmpty();
        assertThat(decision.rejectionReasons()).isEmpty();
    }

    @Test
    void rejectsACategoryTheRoleMayNotBook() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.INSTITUTIONAL_EVENT, TOMORROW,
                "10:00", "11:00", 4);

        AllocationDecision decision = decider.decide(request, court, free());

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.REJECT);
        assertThat(codes(decision)).containsExactly(RejectionCode.CATEGORY_NOT_PERMITTED);
        assertThat(decision.policyReference()).isNull();
    }

    @Test
    void rejectsWhenParticipantsExceedCapacity() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 7);

        AllocationDecision decision = decider.decide(request, court, free());

        assertThat(codes(decision)).containsExactly(RejectionCode.CAPACITY_EXCEEDED);
        assertThat(decision.rejectionReasons().get(0).message()).contains("6");
    }

    @Test
    void rejectsAnInactiveFacility() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 4);

        AllocationDecision decision = decider.decide(request, court,
                new SlotInspection(false, true, List.of(), List.of()));

        assertThat(codes(decision)).containsExactly(RejectionCode.FACILITY_INACTIVE);
    }

    @Test
    void rejectsOutsideOperatingHours() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 4);

        AllocationDecision decision = decider.decide(request, court,
                new SlotInspection(true, false, List.of(), List.of()));

        assertThat(codes(decision)).containsExactly(RejectionCode.OUTSIDE_OPERATING_HOURS);
    }

    @Test
    void rejectsDuringMaintenance() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 4);
        MaintenancePeriod maintenance = new MaintenancePeriod(court, LocalDateTime.of(2026, 11, 3, 8, 0),
                LocalDateTime.of(2026, 11, 3, 12, 0), "Resurfacing");

        AllocationDecision decision = decider.decide(request, court,
                new SlotInspection(true, true, List.of(maintenance), List.of()));

        assertThat(codes(decision)).containsExactly(RejectionCode.UNDER_MAINTENANCE);
    }

    @Test
    void reportsEveryHardProblemTogether() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.FACULTY_STAFF, TOMORROW,
                "10:00", "11:00", 9);

        AllocationDecision decision = decider.decide(request, court,
                new SlotInspection(false, false, List.of(), List.of()));

        assertThat(codes(decision)).containsExactly(RejectionCode.CATEGORY_NOT_PERMITTED,
                RejectionCode.CAPACITY_EXCEEDED, RejectionCode.FACILITY_INACTIVE,
                RejectionCode.OUTSIDE_OPERATING_HOURS);
    }

    @Test
    void aConflictWithoutAnOverrideRequestIsRejectedAsOccupied() {
        SchedulingRequest request = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 4);

        AllocationDecision decision = decider.decide(request, court, conflictWith(studentBooking(1)));

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.REJECT);
        assertThat(codes(decision)).containsExactly(RejectionCode.SLOT_OCCUPIED);
    }

    @Test
    void anAuthorizedHigherPriorityOverrideDisplacesTheConflictingBookings() {
        SchedulingRequest request = overrideRequest(Role.SYSTEM_ADMIN, BookingCategory.INSTITUTIONAL_EVENT,
                TOMORROW, "10:00", "11:00", 4, REASON);

        AllocationDecision decision = decider.decide(request, court,
                conflictWith(studentBooking(1), studentBooking(2)));

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.ALLOCATE_WITH_OVERRIDE);
        assertThat(decision.requiresOverride()).isTrue();
        assertThat(decision.requestWeight()).isEqualTo(30);
        assertThat(decision.policyReference()).isEqualTo("PRIORITY_OVERRIDE:INSTITUTIONAL_EVENT");
        assertThat(decision.displacedBookingIds()).containsExactly(1L, 2L);
        assertThat(decision.rejectionReasons()).isEmpty();
    }

    @Test
    void anUnauthorizedOverrideIsRejectedWithEveryReason() {
        SchedulingRequest request = overrideRequest(Role.STUDENT, BookingCategory.STUDENT, TOMORROW,
                "10:00", "11:00", 4, REASON);

        AllocationDecision decision = decider.decide(request, court, conflictWith(studentBooking(1)));

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.REJECT);
        assertThat(codes(decision)).containsExactly(RejectionCode.SLOT_OCCUPIED,
                RejectionCode.OVERRIDE_ROLE_NOT_ALLOWED, RejectionCode.OVERRIDE_PRIORITY_NOT_HIGHER);
    }

    @Test
    void anOverrideCannotFixAHardRuleViolation() {
        SchedulingRequest request = overrideRequest(Role.SYSTEM_ADMIN, BookingCategory.INSTITUTIONAL_EVENT,
                TOMORROW, "10:00", "11:00", 7, REASON);

        AllocationDecision decision = decider.decide(request, court, conflictWith(studentBooking(1)));

        assertThat(decision.outcome()).isEqualTo(AllocationDecision.Outcome.REJECT);
        assertThat(codes(decision)).containsExactly(RejectionCode.CAPACITY_EXCEEDED, RejectionCode.SLOT_OCCUPIED);
        assertThat(decision.displacedBookingIds()).isEmpty();
    }
}