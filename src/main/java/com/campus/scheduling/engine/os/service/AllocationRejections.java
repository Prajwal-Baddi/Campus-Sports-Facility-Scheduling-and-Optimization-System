package com.campus.scheduling.engine.os.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.campus.scheduling.common.exception.ApiException;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;

/**
 * Maps rejection reasons to HTTP-level exceptions: permission problems to 403, hard rule
 * violations to 422, and slot conflicts (including failed override policies) to 409.
 */
public final class AllocationRejections {

    private static final Set<RejectionCode> PERMISSION = EnumSet.of(
            RejectionCode.CATEGORY_NOT_PERMITTED,
            RejectionCode.OVERRIDE_DISABLED,
            RejectionCode.OVERRIDE_ROLE_NOT_ALLOWED,
            RejectionCode.OVERRIDE_SCOPE_NOT_ALLOWED);

    private static final Set<RejectionCode> HARD_RULE = EnumSet.of(
            RejectionCode.INVALID_REQUEST,
            RejectionCode.FACILITY_NOT_FOUND,
            RejectionCode.FACILITY_INACTIVE,
            RejectionCode.OUTSIDE_OPERATING_HOURS,
            RejectionCode.UNDER_MAINTENANCE,
            RejectionCode.CAPACITY_EXCEEDED);

    private AllocationRejections() {
    }

    /**
     * @param decision a decision whose outcome is {@code REJECT}
     * @return the exception to throw; its message lists the client-safe reasons
     */
    public static ApiException toException(AllocationDecision decision) {
        List<RejectionReason> reasons = decision.rejectionReasons();
        String message = reasons.stream()
                .map(RejectionReason::message)
                .distinct()
                .collect(Collectors.joining(" "));
        if (message.isBlank()) {
            return new BookingConflictException();
        }
        if (reasons.stream().anyMatch(reason -> PERMISSION.contains(reason.code()))) {
            return new OperationNotPermittedException(message);
        }
        if (reasons.stream().anyMatch(reason -> HARD_RULE.contains(reason.code()))) {
            return new BusinessRuleViolationException(message);
        }
        return new BookingConflictException(message);
    }

    /**
     * @return the rejection codes as strings, for audit metadata
     */
    public static List<String> codes(AllocationDecision decision) {
        return decision.rejectionReasons().stream().map(reason -> reason.code().name()).toList();
    }
}