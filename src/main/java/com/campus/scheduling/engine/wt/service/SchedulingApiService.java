package com.campus.scheduling.engine.wt.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.daa.dto.AlternativesResult;
import com.campus.scheduling.engine.daa.dto.BatchAllocationResult;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.service.SchedulingService;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.wt.dto.AlternativesRequest;
import com.campus.scheduling.engine.wt.dto.OptimizeItem;
import com.campus.scheduling.engine.wt.dto.OptimizeRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;

/**
 * E1 adapter between the scheduling endpoints and the E2 {@link SchedulingService}.
 */
@Service
public class SchedulingApiService {

    private final SchedulingService schedulingService;
    private final BookingDataService bookingDataService;

    private final UserDataService userDataService;

    public SchedulingApiService(SchedulingService schedulingService, BookingDataService bookingDataService,
                                UserDataService userDataService) {
        this.schedulingService = schedulingService;
        this.bookingDataService = bookingDataService;
        this.userDataService = userDataService;
    }

    /**
     * @throws ResourceNotFoundException if {@code excludeBookingId} does not exist or belongs to someone else
     *                                   and the caller is not an administrator (404)
     */
    public AlternativesResult alternatives(AlternativesRequest request, AuthenticatedUser principal) {
        Long excludedBookingId = resolveExcludedBooking(request.excludeBookingId(), principal);
        SchedulingRequest schedulingRequest = new SchedulingRequest(
                principal.id(), principal.role(), request.facilityId(), request.date(),
                request.startTime(), request.endTime(), request.participantCount(), request.category(),
                null, Boolean.TRUE.equals(request.overrideRequested()), request.overrideReason(),
                excludedBookingId, userDataService.getById(principal.id()).hasVerifiedInstitutionalEmail());
        return schedulingService.suggestAlternatives(schedulingRequest);
    }

    /**
     * Plans a batch of identified accounts or hypothetical role-based requests.
     */
    public BatchAllocationResult optimize(OptimizeRequest request, AuthenticatedUser principal) {
        List<SchedulingRequest> requests = request.requests().stream()
                .map(item -> toSchedulingRequest(item, principal))
                .toList();
        return schedulingService.optimizeBatch(requests);
    }

    private SchedulingRequest toSchedulingRequest(OptimizeItem item, AuthenticatedUser principal) {
        if (item.requesterId() == null) {
            return new SchedulingRequest(principal.id(),
                    item.requesterRole() == null ? principal.role() : item.requesterRole(),
                    item.facilityId(), item.date(), item.startTime(), item.endTime(),
                    item.participantCount(), item.category(), null, false, null, null);
        }

        User requester = userDataService.getById(item.requesterId());
        if (!requester.isActive()) {
            throw new InvalidRequestException("The batch requester account is inactive.");
        }
        if (item.requesterRole() != null && item.requesterRole() != requester.getRole()) {
            throw new InvalidRequestException("The batch requester role does not match the account.");
        }
        return new SchedulingRequest(requester.getId(), requester.getRole(),
                item.facilityId(), item.date(), item.startTime(), item.endTime(),
                item.participantCount(), item.category(), null, false, null, null,
                requester.hasVerifiedInstitutionalEmail());
    }

    private Long resolveExcludedBooking(Long bookingId, AuthenticatedUser principal) {
        if (bookingId == null) {
            return null;
        }
        Booking booking = bookingDataService.getDetailedById(bookingId);
        if (!principal.role().isAdmin() && !booking.getUser().getId().equals(principal.id())) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        return booking.getId();
    }
}