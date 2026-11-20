package com.campus.scheduling.engine.wt.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.daa.dto.AlternativesResult;
import com.campus.scheduling.engine.daa.dto.BatchAllocationResult;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.service.SchedulingService;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.wt.dto.AlternativesRequest;
import com.campus.scheduling.engine.wt.dto.OptimizeRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;

/**
 * E1 adapter between the scheduling endpoints and the E2 {@link SchedulingService}.
 */
@Service
public class SchedulingApiService {

    private final SchedulingService schedulingService;
    private final BookingDataService bookingDataService;

    public SchedulingApiService(SchedulingService schedulingService, BookingDataService bookingDataService) {
        this.schedulingService = schedulingService;
        this.bookingDataService = bookingDataService;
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
                excludedBookingId);
        return schedulingService.suggestAlternatives(schedulingRequest);
    }

    /**
     * Plans a batch. Overrides are never part of a plan, and the requester id is the calling administrator.
     */
    public BatchAllocationResult optimize(OptimizeRequest request, AuthenticatedUser principal) {
        List<SchedulingRequest> requests = request.requests().stream()
                .map(item -> new SchedulingRequest(
                        principal.id(),
                        item.requesterRole() == null ? principal.role() : item.requesterRole(),
                        item.facilityId(), item.date(), item.startTime(), item.endTime(),
                        item.participantCount(), item.category(), null, false, null, null))
                .toList();
        return schedulingService.optimizeBatch(requests);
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