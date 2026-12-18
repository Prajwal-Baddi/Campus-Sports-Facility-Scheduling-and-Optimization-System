package com.campus.scheduling.engine.daa.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.engine.daa.model.DisplacementCandidate;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;

/**
 * Priority rules (E2).
 *
 * <p><b>Weights</b> come from {@code app.scheduling.priority.category-weights}. <b>Override rules</b>
 * come from {@code app.scheduling.override.*}. <b>Category eligibility</b> is the fixed table below.</p>
 *
 * <p>An override never displaces "everything". It is permitted only when all checks in
 * {@link #checkOverride} pass, and the caller must write an audit record for it.</p>
 */
@Service
public class PriorityPolicy {

    /** Which booking categories each role may book. Institutional events require an admin role. */
    private static final Map<Role, Set<BookingCategory>> PERMITTED_CATEGORIES = Map.of(
            Role.STUDENT, Set.of(BookingCategory.STUDENT, BookingCategory.OTHERS),
            Role.OTHERS, Set.of(BookingCategory.OTHERS),
            Role.FACULTY_STAFF,
            Set.of(BookingCategory.FACULTY_STAFF, BookingCategory.STUDENT, BookingCategory.OTHERS),
            Role.INSTITUTIONAL_ADMIN, Set.of(BookingCategory.values()),
            Role.SYSTEM_ADMIN, Set.of(BookingCategory.values()));

    private final SchedulingProperties properties;
    private final Clock clock;

    public PriorityPolicy(SchedulingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** @return the configured priority weight of a category */
    public int weightOf(BookingCategory category) {
        return properties.priority().weightOf(category);
    }

    public int weightOf(SchedulingRequest request) {
        int categoryWeight = weightOf(request.category());
        return hasInstitutionalEmailBonus(request) ? categoryWeight + 1 : categoryWeight;
    }

    private static boolean hasInstitutionalEmailBonus(SchedulingRequest request) {
        return request.category() == BookingCategory.OTHERS && request.verifiedInstitutionalEmail();
    }

    public boolean isCategoryAllowed(Role role, BookingCategory category) {
        return role != null && category != null
                && PERMITTED_CATEGORIES.getOrDefault(role, Set.of()).contains(category);
    }

    /**
     * @throws OperationNotPermittedException if the role may not book the category (HTTP 403)
     */
    public void requireCategoryAllowed(Role role, BookingCategory category) {
        if (!isCategoryAllowed(role, category)) {
            throw new OperationNotPermittedException(
                    "Your role is not permitted to make bookings in the category " + category + ".");
        }
    }

    /**
     * Value for {@code Booking.policyReference} (at most 100 characters).
     *
     * @param overrideApplied true if the booking was granted by displacing other bookings
     */
    public String policyReference(BookingCategory category, boolean overrideApplied) {
        return (overrideApplied ? "PRIORITY_OVERRIDE:" : "CATEGORY_WEIGHTS:") + category.name();
    }

    public String policyReference(SchedulingRequest request, boolean overrideApplied) {
        String reference = policyReference(request.category(), overrideApplied);
        return hasInstitutionalEmailBonus(request) ? reference + ":KLETECH_EMAIL" : reference;
    }

    /**
     * Checks every override rule against the conflicting bookings.
     *
     * @return all violated rules; empty means the override is permitted
     */
    public List<RejectionReason> checkOverride(SchedulingRequest request, List<DisplacementCandidate> conflicts) {
        SchedulingProperties.OverridePolicy policy = properties.override();
        List<RejectionReason> reasons = new ArrayList<>();

        if (!policy.enabled()) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_DISABLED));
            return reasons;
        }
        if (!policy.isRoleAllowed(request.requesterRole())) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_ROLE_NOT_ALLOWED));
        }

        // Faculty may replace student reservations only; broader overrides remain administrative.
        if (request.requesterRole() == Role.FACULTY_STAFF
                && (request.category() != BookingCategory.FACULTY_STAFF
                    || conflicts.stream().anyMatch(conflict -> conflict.category() != BookingCategory.STUDENT))) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_SCOPE_NOT_ALLOWED));
        }

        String justification = request.overrideReason() == null ? "" : request.overrideReason().trim();
        if (justification.length() < policy.minReasonLength()) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_REASON_TOO_SHORT,
                    "A priority override requires a written justification of at least "
                            + policy.minReasonLength() + " characters."));
        }

        int requestWeight = weightOf(request);
        if (conflicts.stream().anyMatch(conflict -> conflict.priorityWeight() >= requestWeight)) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_PRIORITY_NOT_HIGHER));
        }

        if (conflicts.size() > policy.maxDisplacedBookings()) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_TOO_MANY_BOOKINGS,
                    "An override may displace at most " + policy.maxDisplacedBookings() + " booking(s)."));
        }

        LocalDateTime now = LocalDateTime.now(clock);
        boolean tooSoon = conflicts.stream().anyMatch(conflict ->
                Duration.between(now, conflict.startDateTime()).toMinutes() < policy.minNoticeMinutes());
        if (tooSoon) {
            reasons.add(RejectionReason.of(RejectionCode.OVERRIDE_INSUFFICIENT_NOTICE,
                    "Bookings can only be displaced with at least " + policy.minNoticeMinutes()
                            + " minutes of notice."));
        }
        return reasons;
    }
}