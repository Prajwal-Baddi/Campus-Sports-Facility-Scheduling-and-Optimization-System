package com.campus.scheduling.engine.wt.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.query.BookingSearchCriteria;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;
import com.campus.scheduling.engine.os.concurrency.BookingLockService;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;
import com.campus.scheduling.engine.wt.dto.CreateMaintenanceRequest;
import com.campus.scheduling.engine.wt.dto.MaintenanceResponse;

/**
 * E1 administrative maintenance scheduling. Not transactional itself: it runs through
 * {@link TransactionalExecutor}, so callers must not hold a transaction.
 *
 * <p>Existing confirmed bookings that overlap the window are <b>not</b> cancelled. They are reported
 * so an administrator can cancel them; new bookings in the window are rejected by E2 and E3.</p>
 */
@Service
public class AdminMaintenanceService {

    static final int MAX_DURATION_DAYS = 365;
    private static final int MAX_LISTED_BOOKINGS = 200;

    private final TransactionalExecutor executor;
    private final BookingLockService lockService;
    private final MaintenanceDataService maintenanceDataService;
    private final BookingDataService bookingDataService;
    private final AuditService auditService;
    private final Clock clock;

    public AdminMaintenanceService(TransactionalExecutor executor,
                                   BookingLockService lockService,
                                   MaintenanceDataService maintenanceDataService,
                                   BookingDataService bookingDataService,
                                   AuditService auditService,
                                   Clock clock) {
        this.executor = executor;
        this.lockService = lockService;
        this.maintenanceDataService = maintenanceDataService;
        this.bookingDataService = bookingDataService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * @param actorId id of the authenticated administrator
     * @throws BusinessRuleViolationException                                    window already over, or longer than 365 days (422)
     * @throws com.campus.scheduling.common.exception.ResourceNotFoundException unknown facility (404)
     */
    public MaintenanceResponse schedule(Long facilityId, CreateMaintenanceRequest request, Long actorId) {
        LocalDateTime start = request.startDateTime();
        LocalDateTime end = request.endDateTime();
        if (!end.isAfter(LocalDateTime.now(clock))) {
            throw new BusinessRuleViolationException("The maintenance window must end in the future.");
        }
        if (Duration.between(start, end).toDays() > MAX_DURATION_DAYS) {
            throw new BusinessRuleViolationException(
                    "A maintenance window may last at most " + MAX_DURATION_DAYS + " days.");
        }

        return executor.execute("maintenance.create", () -> {
            // Lock first (serializes with in-flight bookings), then read and write.
            lockService.lockFacility(facilityId);
            MaintenancePeriod period = maintenanceDataService.create(facilityId, start, end, request.reason());

            Pageable pageable = PageRequest.of(0, MAX_LISTED_BOOKINGS,
                    Sort.by("bookingDate", "startTime", "id"));
            BookingSearchCriteria criteria = new BookingSearchCriteria(null, facilityId, null,
                    BookingStatus.CONFIRMED, null, start.toLocalDate(), end.toLocalDate());
            Page<Booking> candidates = bookingDataService.search(criteria, pageable);
            List<Long> overlapping = candidates.getContent().stream()
                    .filter(b -> period.overlapsBooking(b.getBookingDate(), b.getStartTime(), b.getEndTime()))
                    .map(Booking::getId)
                    .toList();
            boolean complete = !candidates.hasNext();

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("facilityId", facilityId);
            metadata.put("start", start.toString());
            metadata.put("end", end.toString());
            metadata.put("overlappingConfirmedBookings", overlapping.size());
            metadata.put("overlapListComplete", complete);
            auditService.record(actorId, AuditAction.MAINTENANCE_SCHEDULED, AuditLog.ENTITY_MAINTENANCE_PERIOD,
                    period.getId(), request.reason().trim(), auditService.toMetadata(metadata));

            return MaintenanceResponse.from(period, overlapping, complete);
        });
    }
}