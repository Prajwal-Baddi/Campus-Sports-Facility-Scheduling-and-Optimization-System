package com.campus.scheduling.engine.daa.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.engine.daa.model.DisplacementCandidate;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import static com.campus.scheduling.support.TestData.NOW;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.clock;
import static com.campus.scheduling.support.TestData.overrideRequest;
import static com.campus.scheduling.support.TestData.properties;

class PriorityPolicyTest {

    private static final String REASON = "Annual sports day for the whole campus";

    private final PriorityPolicy policy = new PriorityPolicy(properties(), clock());

    private static DisplacementCandidate candidate(long id, int weight, LocalDateTime start) {
        return new DisplacementCandidate(id, BookingCategory.STUDENT, weight, start);
    }

    private static SchedulingRequest adminEvent(String reason) {
        return overrideRequest(Role.SYSTEM_ADMIN, BookingCategory.INSTITUTIONAL_EVENT, TOMORROW,
                "10:00", "11:00", 10, reason);
    }

    private static List<RejectionCode> codes(List<RejectionReason> reasons) {
        return reasons.stream().map(RejectionReason::code).toList();
    }

    // ------------------------------------------------------------------ weights and eligibility

    @Test
    void weightsComeFromConfiguration() {
        assertThat(policy.weightOf(BookingCategory.STUDENT)).isEqualTo(10);
        assertThat(policy.weightOf(BookingCategory.FACULTY_STAFF)).isEqualTo(20);
        assertThat(policy.weightOf(BookingCategory.INSTITUTIONAL_EVENT)).isEqualTo(30);
        assertThat(policy.weightOf(BookingCategory.OTHERS)).isEqualTo(5);
    }

    @Test
    void studentsMayBookStudentAndOtherCategoriesOnly() {
        assertThat(policy.isCategoryAllowed(Role.STUDENT, BookingCategory.STUDENT)).isTrue();
        assertThat(policy.isCategoryAllowed(Role.STUDENT, BookingCategory.OTHERS)).isTrue();
        assertThat(policy.isCategoryAllowed(Role.STUDENT, BookingCategory.FACULTY_STAFF)).isFalse();
        assertThat(policy.isCategoryAllowed(Role.STUDENT, BookingCategory.INSTITUTIONAL_EVENT)).isFalse();
    }

    @Test
    void facultyMayBookEverythingExceptInstitutionalEvents() {
        assertThat(policy.isCategoryAllowed(Role.FACULTY_STAFF, BookingCategory.FACULTY_STAFF)).isTrue();
        assertThat(policy.isCategoryAllowed(Role.FACULTY_STAFF, BookingCategory.STUDENT)).isTrue();
        assertThat(policy.isCategoryAllowed(Role.FACULTY_STAFF, BookingCategory.OTHERS)).isTrue();
        assertThat(policy.isCategoryAllowed(Role.FACULTY_STAFF, BookingCategory.INSTITUTIONAL_EVENT)).isFalse();
    }

    @Test
    void administratorsMayBookEveryCategory() {
        for (Role role : Set.of(Role.INSTITUTIONAL_ADMIN, Role.SYSTEM_ADMIN)) {
            for (BookingCategory category : BookingCategory.values()) {
                assertThat(policy.isCategoryAllowed(role, category)).as("%s / %s", role, category).isTrue();
            }
        }
    }

    @Test
    void nullRoleOrCategoryIsNotAllowed() {
        assertThat(policy.isCategoryAllowed(null, BookingCategory.STUDENT)).isFalse();
        assertThat(policy.isCategoryAllowed(Role.STUDENT, null)).isFalse();
    }

    @Test
    void requireCategoryAllowedThrowsForbidden() {
        assertThatThrownBy(() -> policy.requireCategoryAllowed(Role.STUDENT, BookingCategory.INSTITUTIONAL_EVENT))
                .isInstanceOf(OperationNotPermittedException.class);
        policy.requireCategoryAllowed(Role.STUDENT, BookingCategory.STUDENT);
    }

    @Test
    void policyReferenceDistinguishesOverrides() {
        assertThat(policy.policyReference(BookingCategory.STUDENT, false)).isEqualTo("CATEGORY_WEIGHTS:STUDENT");
        assertThat(policy.policyReference(BookingCategory.INSTITUTIONAL_EVENT, true))
                .isEqualTo("PRIORITY_OVERRIDE:INSTITUTIONAL_EVENT");
    }

    // ------------------------------------------------------------------ override rules

    @Test
    void permitsAnOverrideThatSatisfiesEveryRule() {
        List<DisplacementCandidate> conflicts = List.of(candidate(1, 10, NOW.plusDays(1)));

        assertThat(policy.checkOverride(adminEvent(REASON), conflicts)).isEmpty();
    }

    @Test
    void onlyConfiguredAdministrativeRolesMayOverride() {
        SchedulingRequest faculty = overrideRequest(Role.FACULTY_STAFF, BookingCategory.FACULTY_STAFF,
                TOMORROW, "10:00", "11:00", 10, REASON);

        assertThat(codes(policy.checkOverride(faculty, List.of(candidate(1, 5, NOW.plusDays(1))))))
                .containsExactly(RejectionCode.OVERRIDE_ROLE_NOT_ALLOWED);
    }

    @Test
    void requiresAWrittenJustification() {
        List<DisplacementCandidate> conflicts = List.of(candidate(1, 10, NOW.plusDays(1)));

        assertThat(codes(policy.checkOverride(adminEvent("too short"), conflicts)))
                .containsExactly(RejectionCode.OVERRIDE_REASON_TOO_SHORT);
        assertThat(codes(policy.checkOverride(adminEvent(null), conflicts)))
                .containsExactly(RejectionCode.OVERRIDE_REASON_TOO_SHORT);
        assertThat(codes(policy.checkOverride(adminEvent("   " + "a".repeat(10) + "   "), conflicts)))
                .containsExactly(RejectionCode.OVERRIDE_REASON_TOO_SHORT);
    }

    @Test
    void requestPriorityMustBeStrictlyHigherThanEveryConflict() {
        List<DisplacementCandidate> equal = List.of(candidate(1, 30, NOW.plusDays(1)));
        List<DisplacementCandidate> mixed = List.of(candidate(1, 10, NOW.plusDays(1)), candidate(2, 30, NOW.plusDays(1)));

        assertThat(codes(policy.checkOverride(adminEvent(REASON), equal)))
                .containsExactly(RejectionCode.OVERRIDE_PRIORITY_NOT_HIGHER);
        assertThat(codes(policy.checkOverride(adminEvent(REASON), mixed)))
                .containsExactly(RejectionCode.OVERRIDE_PRIORITY_NOT_HIGHER);
    }

    @Test
    void limitsTheNumberOfDisplacedBookings() {
        List<DisplacementCandidate> three = List.of(candidate(1, 10, NOW.plusDays(1)),
                candidate(2, 10, NOW.plusDays(1)), candidate(3, 10, NOW.plusDays(1)));
        List<DisplacementCandidate> four = List.of(candidate(1, 10, NOW.plusDays(1)),
                candidate(2, 10, NOW.plusDays(1)), candidate(3, 10, NOW.plusDays(1)),
                candidate(4, 10, NOW.plusDays(1)));

        assertThat(policy.checkOverride(adminEvent(REASON), three)).isEmpty();
        assertThat(codes(policy.checkOverride(adminEvent(REASON), four)))
                .containsExactly(RejectionCode.OVERRIDE_TOO_MANY_BOOKINGS);
    }

    @Test
    void requiresMinimumNoticeBeforeTheDisplacedBookingStarts() {
        // Minimum notice is 120 minutes; the fixed clock is 09:00.
        assertThat(codes(policy.checkOverride(adminEvent(REASON), List.of(candidate(1, 10, NOW.plusMinutes(60))))))
                .containsExactly(RejectionCode.OVERRIDE_INSUFFICIENT_NOTICE);
        assertThat(policy.checkOverride(adminEvent(REASON), List.of(candidate(1, 10, NOW.plusMinutes(120)))))
                .isEmpty();
    }

    @Test
    void reportsAllViolatedRulesTogether() {
        SchedulingRequest student = overrideRequest(Role.STUDENT, BookingCategory.STUDENT, TOMORROW,
                "10:00", "11:00", 4, "no");
        List<DisplacementCandidate> conflicts = List.of(candidate(1, 10, NOW.plusMinutes(30)));

        assertThat(codes(policy.checkOverride(student, conflicts))).containsExactly(
                RejectionCode.OVERRIDE_ROLE_NOT_ALLOWED,
                RejectionCode.OVERRIDE_REASON_TOO_SHORT,
                RejectionCode.OVERRIDE_PRIORITY_NOT_HIGHER,
                RejectionCode.OVERRIDE_INSUFFICIENT_NOTICE);
    }

    @Test
    void aDisabledPolicyRefusesEveryOverride() {
        SchedulingProperties.OverridePolicy disabled = new SchedulingProperties.OverridePolicy(
                false, Set.of(Role.SYSTEM_ADMIN), 20, 3, 120);
        PriorityPolicy disabledPolicy = new PriorityPolicy(properties(disabled), clock());

        assertThat(codes(disabledPolicy.checkOverride(adminEvent(REASON),
                List.of(candidate(1, 10, NOW.plusDays(1))))))
                .containsExactly(RejectionCode.OVERRIDE_DISABLED);
    }

    @Test
    void overridePolicyRejectsNonAdministrativeRolesInConfiguration() {
        assertThatThrownBy(() -> new SchedulingProperties.OverridePolicy(
                true, Set.of(Role.STUDENT), 20, 3, 120)).isInstanceOf(IllegalArgumentException.class);
    }
}