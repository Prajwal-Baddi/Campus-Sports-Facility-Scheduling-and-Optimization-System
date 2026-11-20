package com.campus.scheduling.engine.wt.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.query.BookingSearchCriteria;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.FacilityUpdate;
import com.campus.scheduling.engine.os.concurrency.BookingLockService;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;
import com.campus.scheduling.engine.wt.dto.CreateFacilityRequest;
import com.campus.scheduling.engine.wt.dto.FacilityResponse;
import com.campus.scheduling.engine.wt.dto.UpdateFacilityRequest;

@Service
public class AdminFacilityService {

    private static final Set<String> BOOKING_RELEVANT_FIELDS
            = Set.of("active", "openingTime", "closingTime", "capacity", "sportType");

    private static final int MAX_AUDIT_VALUE_LENGTH = 200;
    private static final int BOOKING_VALIDATION_PAGE_SIZE = 200;

    private final TransactionalExecutor executor;
    private final BookingLockService lockService;
    private final FacilityDataService facilityDataService;
    private final BookingDataService bookingDataService;
    private final AuditService auditService;
    private final Clock clock;

    public AdminFacilityService(TransactionalExecutor executor,
            BookingLockService lockService,
            FacilityDataService facilityDataService,
            BookingDataService bookingDataService,
            AuditService auditService,
            Clock clock) {
        this.executor = executor;
        this.lockService = lockService;
        this.facilityDataService = facilityDataService;
        this.bookingDataService = bookingDataService;
        this.auditService = auditService;
        this.clock = clock;
    }

    private boolean hasActuallyFutureConfirmedBookings(
            BookingSearchCriteria criteria, LocalDate today) {

        Page<Booking> page = bookingDataService.search(
                criteria, PageRequest.of(0, BOOKING_VALIDATION_PAGE_SIZE));

        while (true) {
            for (Booking booking : page.getContent()) {
                if (booking.getBookingDate().isAfter(today)
                        || booking.getEndTime().isAfter(LocalTime.now(clock))) {
                    return true;
                }
            }

            if (!page.hasNext()) {
                return false;
            }

            page = bookingDataService.search(
                    criteria, PageRequest.of(page.getNumber() + 1, BOOKING_VALIDATION_PAGE_SIZE));
        }
    }

    public FacilityResponse create(CreateFacilityRequest request, Long actorId) {
        return executor.execute("facility.create", () -> {
            Facility facility = facilityDataService.create(request.name(), request.sportType(),
                    request.location(), request.capacity(), request.openingTime(), request.closingTime(),
                    request.restrictions());

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("name", abbreviate(facility.getName()));
            metadata.put("sportType", facility.getSportType().name());
            metadata.put("capacity", facility.getCapacity());
            metadata.put("openingTime", facility.getOpeningTime().toString());
            metadata.put("closingTime", facility.getClosingTime().toString());

            auditService.record(actorId, AuditAction.FACILITY_CREATED, AuditLog.ENTITY_FACILITY,
                    facility.getId(), null, auditService.toMetadata(metadata));

            return FacilityResponse.from(facility);
        });
    }

    public FacilityResponse update(Long id, UpdateFacilityRequest request, Long actorId) {
        if (request.isEmpty()) {
            throw new InvalidRequestException("At least one field must be provided.");
        }

        FacilityUpdate changes = new FacilityUpdate(request.name(), request.sportType(), request.location(),
                request.capacity(), request.openingTime(), request.closingTime(), request.active(),
                request.restrictions());

        return executor.execute("facility.update", () -> {
            // Lock first, then read: the snapshot below reflects the committed state.
            Facility locked = lockService.lockFacility(id);
            FacilityResponse before = FacilityResponse.from(locked);

            validateAgainstFutureBookings(locked, changes);

            Facility updated = facilityDataService.update(id, changes);
            FacilityResponse after = FacilityResponse.from(updated);

            Map<String, Object> differences = diff(before, after);
            if (differences.isEmpty()) {
                return after;
            }

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("changes", differences);

            if (differences.keySet().stream().anyMatch(BOOKING_RELEVANT_FIELDS::contains)) {
                metadata.put("futureConfirmedBookings", countFutureConfirmedBookings(id));
            }

            auditService.record(actorId, AuditAction.FACILITY_UPDATED, AuditLog.ENTITY_FACILITY,
                    id, null, auditService.toMetadata(metadata));

            return after;
        });
    }

    private void validateAgainstFutureBookings(Facility facility, FacilityUpdate changes) {
        int newCapacity = changes.capacity() != null
                ? changes.capacity() : facility.getCapacity();

        LocalTime newOpening = changes.openingTime() != null
                ? changes.openingTime() : facility.getOpeningTime();

        LocalTime newClosing = changes.closingTime() != null
                ? changes.closingTime() : facility.getClosingTime();

        boolean newActive = changes.active() != null
                ? changes.active() : facility.isActive();

        LocalDate today = LocalDate.now(clock);

        BookingSearchCriteria criteria = new BookingSearchCriteria(
                null, facility.getId(), null, BookingStatus.CONFIRMED,
                null, today, null);

        if (!newActive) {
            if (hasActuallyFutureConfirmedBookings(criteria, today)) {
                throw new BusinessRuleViolationException(
                        "A facility with future confirmed bookings cannot be deactivated.");
            }
            return;
        }

        PageRequest firstPage = PageRequest.of(0, BOOKING_VALIDATION_PAGE_SIZE);
        Page<Booking> page = bookingDataService.search(criteria, firstPage);

        while (true) {
            for (Booking booking : page.getContent()) {
                if (!booking.getBookingDate().isAfter(today)
                        && !booking.getEndTime().isAfter(LocalTime.now(clock))) {
                    continue;
                }

                if (booking.getParticipantCount() > newCapacity) {
                    throw new BusinessRuleViolationException(
                            "Capacity cannot be reduced below the participant count of future confirmed booking "
                            + booking.getId() + ".");
                }

                if (!booking.getStartTime().isBefore(newOpening)
                        && !booking.getEndTime().isAfter(newClosing)) {
                    continue;
                }

                throw new BusinessRuleViolationException(
                        "Operating hours cannot be changed because future confirmed booking "
                        + booking.getId() + " falls outside the proposed hours.");
            }

            if (!page.hasNext()) {
                break;
            }

            page = bookingDataService.search(criteria,
                    PageRequest.of(page.getNumber() + 1, BOOKING_VALIDATION_PAGE_SIZE));
        }
    }

    private boolean hasFutureConfirmedBookings(BookingSearchCriteria criteria) {
        return bookingDataService.search(criteria, PageRequest.of(0, 1)).hasContent();
    }

    private long countFutureConfirmedBookings(Long facilityId) {
        BookingSearchCriteria criteria = new BookingSearchCriteria(null, facilityId, null,
                BookingStatus.CONFIRMED, null, LocalDate.now(clock), null);

        return bookingDataService.search(criteria, PageRequest.of(0, 1)).getTotalElements();
    }

    private static Map<String, Object> diff(FacilityResponse before, FacilityResponse after) {
        Map<String, Object> changes = new LinkedHashMap<>();
        compare(changes, "name", before.name(), after.name());
        compare(changes, "sportType", before.sportType(), after.sportType());
        compare(changes, "location", before.location(), after.location());
        compare(changes, "capacity", before.capacity(), after.capacity());
        compare(changes, "openingTime", before.openingTime(), after.openingTime());
        compare(changes, "closingTime", before.closingTime(), after.closingTime());
        compare(changes, "active", before.active(), after.active());
        compare(changes, "restrictions", before.restrictions(), after.restrictions());
        return changes;
    }

    private static void compare(Map<String, Object> changes, String field, Object from, Object to) {
        if (Objects.equals(from, to)) {
            return;
        }

        Map<String, Object> change = new LinkedHashMap<>();
        change.put("from", from == null ? null : abbreviate(from.toString()));
        change.put("to", to == null ? null : abbreviate(to.toString()));
        changes.put(field, change);
    }

    private static String abbreviate(String value) {
        return value.length() <= MAX_AUDIT_VALUE_LENGTH
                ? value : value.substring(0, MAX_AUDIT_VALUE_LENGTH) + "...";
    }
}
