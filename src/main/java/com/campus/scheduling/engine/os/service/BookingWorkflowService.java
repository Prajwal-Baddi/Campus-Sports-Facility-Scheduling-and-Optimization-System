package com.campus.scheduling.engine.os.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.InvalidStateTransitionException;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.RequestAnalysis;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.dbms.repository.BookingRepository;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.daa.service.AllocationDecider;
import com.campus.scheduling.engine.daa.service.PriorityPolicy;
import com.campus.scheduling.engine.daa.service.RequestValidator;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.os.concurrency.BookingConsistencyChecker;
import com.campus.scheduling.engine.os.concurrency.BookingLockService;
import com.campus.scheduling.engine.os.concurrency.LockedBooking;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;

/**
 * E3 booking workflows.
 *
 * <p>Create: validate, then in one transaction: load user, lock facility, re-read and inspect the
 * slot, decide (including priority override), write booking and audit rows, commit. Cancel and
 * reschedule: lock facility then booking, authorize, check state and time rules, write, audit.
 * Any exception rolls back every change made by the attempt.</p>
 *
 * <p>This class is intentionally not transactional and must not be called from inside a
 * transaction, because {@link TransactionalExecutor} owns the transaction and retry loop.</p>
 */
@Service
public class BookingWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(BookingWorkflowService.class);

    private static final int MAX_REASON_LENGTH = 500;

    private final TransactionalExecutor executor;
    private final BookingLockService lockService;
    private final BookingConsistencyChecker consistencyChecker;
    private final RequestValidator requestValidator;
    private final PriorityPolicy priorityPolicy;
    private final AllocationDecider allocationDecider;
    private final BookingDataService bookingDataService;
    private final UserDataService userDataService;
    private final AuditService auditService;
    private final BookingRepository bookings;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public BookingWorkflowService(TransactionalExecutor executor,
                                  BookingLockService lockService,
                                  BookingConsistencyChecker consistencyChecker,
                                  RequestValidator requestValidator,
                                  PriorityPolicy priorityPolicy,
                                  AllocationDecider allocationDecider,
                                  BookingDataService bookingDataService,
                                  UserDataService userDataService,
                                  AuditService auditService,
                                  BookingRepository bookings,
                                  Clock clock,
                                  ApplicationEventPublisher events) {
        this.executor = executor;
        this.lockService = lockService;
        this.consistencyChecker = consistencyChecker;
        this.requestValidator = requestValidator;
        this.priorityPolicy = priorityPolicy;
        this.allocationDecider = allocationDecider;
        this.bookingDataService = bookingDataService;
        this.userDataService = userDataService;
        this.auditService = auditService;
        this.bookings = bookings;
        this.clock = clock;
        this.events = events;
    }

    // ------------------------------------------------------------------ create (with optional override)

    /**
     * Creates a confirmed booking or waitlists an occupied slot, displacing bookings only for an
     * override and every override rule is satisfied.
     *
     * @throws InvalidRequestException        malformed request (400)
     * @throws BusinessRuleViolationException scheduling rule broken (422)
     * @throws OperationNotPermittedException category or override not permitted, inactive account (403)
     * @throws ResourceNotFoundException      unknown facility (404)
     * @throws com.campus.scheduling.common.exception.BookingConflictException slot taken (409)
     * @throws com.campus.scheduling.common.exception.ResourceBusyException    lock contention persisted (503)
     */
    public BookingWorkflowResult createBooking(SchedulingRequest request) {
        RequestAnalysis analysis = requestValidator.requireValid(request);
        TimeInterval interval = analysis.interval();
        priorityPolicy.requireCategoryAllowed(request.requesterRole(), request.category());

        CreateAttempt attempt = executor.execute("booking.create", () -> attemptCreate(request, interval));

        if (attempt.rejection() != null) {
            recordRejectedOverride(request, attempt.rejection());
            throw AllocationRejections.toException(attempt.rejection());
        }
        return attempt.result();
    }

    private CreateAttempt attemptCreate(SchedulingRequest request, TimeInterval interval) {
        User user = requireCurrentUser(request.requesterId(), request.requesterRole());
        Facility facility = lockService.lockFacility(request.facilityId());

        SlotInspection inspection = consistencyChecker.inspect(
                facility, request.date(), interval.start(), interval.end(), null);
        SchedulingRequest evaluated = request.withVerifiedInstitutionalEmail(user.hasVerifiedInstitutionalEmail());
        AllocationDecision decision = allocationDecider.decide(evaluated, facility, inspection);
        if (!decision.isAllocated()) {

            if (!request.overrideRequested() && decision.rejectionReasons().size() == 1
                    && decision.rejectionReasons().getFirst().code() == RejectionCode.SLOT_OCCUPIED) {
                List<Booking> waiting = bookings.findByFacilityIdAndBookingDateAndStatusOrderByPriorityWeightDescIdAsc(
                        facility.getId(), request.date(), BookingStatus.WAITLISTED);
                for (Booking existing : waiting) {
                    if (existing.getUser().getId().equals(user.getId())
                            && existing.getStartTime().equals(interval.start())
                            && existing.getEndTime().equals(interval.end())) {
                        return new CreateAttempt(new BookingWorkflowResult(BookingView.from(existing), List.of()), null);
                    }
                }
                Booking queued = new Booking(user, facility, request.date(), interval.start(), interval.end(),
                        request.participantCount(), request.category(), decision.requestWeight(),
                        priorityPolicy.policyReference(evaluated, false), blankToNull(request.purpose()));
                queued.waitlist();
                queued = bookingDataService.save(queued);
                auditService.record(user.getId(), AuditAction.BOOKING_CREATED, AuditLog.ENTITY_BOOKING,
                        queued.getId(), "Added to waitlist", auditService.toMetadata(Map.of("status", "WAITLISTED")));
                return new CreateAttempt(new BookingWorkflowResult(BookingView.from(queued), List.of()), null);
            }
            return new CreateAttempt(null, decision);
        }

        List<Booking> victims = List.of();
        if (decision.requiresOverride()) {
            victims = inspection.conflicts();
            String displacementReason = limit(
                    "Displaced by a priority override: " + request.overrideReason().trim(), MAX_REASON_LENGTH);
            for (Booking victim : victims) {
                victim.displace(displacementReason);
                bookingDataService.save(victim);
            }
        }

        Booking booking = bookingDataService.save(new Booking(
                user, facility, request.date(), interval.start(), interval.end(),
                request.participantCount(), request.category(), decision.requestWeight(),
                decision.policyReference(), blankToNull(request.purpose())));

        writeCreateAudit(user, booking, decision, request, victims);
        for (Booking victim : victims) {
            User owner = victim.getUser();
            if (owner.getRole() == Role.STUDENT) {
                events.publishEvent(new StudentBookingDisplaced(victim.getId(), owner.getEmail(),
                        facility.getName(), victim.getBookingDate(), victim.getStartTime(), victim.getEndTime()));
            }
        }

        List<Long> displacedIds = victims.stream().map(Booking::getId).toList();
        return new CreateAttempt(new BookingWorkflowResult(BookingView.from(booking), displacedIds), null);
    }

    private void writeCreateAudit(User actor, Booking booking, AllocationDecision decision,
                                  SchedulingRequest request, List<Booking> victims) {
        Map<String, Object> created = new LinkedHashMap<>();
        created.put("facilityId", booking.getFacility().getId());
        created.put("date", booking.getBookingDate().toString());
        created.put("startTime", booking.getStartTime().toString());
        created.put("endTime", booking.getEndTime().toString());
        created.put("category", booking.getCategory().name());
        created.put("priorityWeight", decision.requestWeight());
        created.put("policyReference", decision.policyReference());
        created.put("outcome", decision.outcome().name());
        auditService.record(actor.getId(), AuditAction.BOOKING_CREATED, AuditLog.ENTITY_BOOKING,
                booking.getId(), null, auditService.toMetadata(created));

        if (!decision.requiresOverride()) {
            return;
        }

        Map<String, Object> override = new LinkedHashMap<>();
        override.put("requestWeight", decision.requestWeight());
        override.put("displacedBookingIds", victims.stream().map(Booking::getId).toList());
        override.put("displacedWeights", victims.stream().map(Booking::getPriorityWeight).toList());
        auditService.record(actor.getId(), AuditAction.PRIORITY_OVERRIDE, AuditLog.ENTITY_BOOKING,
                booking.getId(), request.overrideReason().trim(), auditService.toMetadata(override));

        for (Booking victim : victims) {
            Map<String, Object> displaced = new LinkedHashMap<>();
            displaced.put("displacedByBookingId", booking.getId());
            displaced.put("ownerUserId", victim.getUser().getId());
            displaced.put("priorityWeight", victim.getPriorityWeight());
            displaced.put("date", victim.getBookingDate().toString());
            displaced.put("startTime", victim.getStartTime().toString());
            displaced.put("endTime", victim.getEndTime().toString());
            auditService.record(actor.getId(), AuditAction.BOOKING_DISPLACED, AuditLog.ENTITY_BOOKING,
                    victim.getId(), request.overrideReason().trim(), auditService.toMetadata(displaced));
        }
    }

    /**
     * Rejected override attempts are audited in their own transaction. Ordinary conflicts are not
     * audited, so clients cannot flood the audit log. A failure to audit never masks the rejection.
     */
    private void recordRejectedOverride(SchedulingRequest request, AllocationDecision rejection) {
        if (!request.overrideRequested()) {
            return;
        }
        try {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("date", request.date().toString());
            metadata.put("startTime", request.startTime().toString());
            metadata.put("endTime", request.endTime().toString());
            metadata.put("category", request.category().name());
            metadata.put("rejectionCodes", AllocationRejections.codes(rejection));
            auditService.recordIndependently(request.requesterId(), AuditAction.BOOKING_REJECTED,
                    AuditLog.ENTITY_FACILITY, request.facilityId(), request.overrideReason(),
                    auditService.toMetadata(metadata));
        } catch (RuntimeException ex) {
            log.warn("Could not record the rejected override attempt: {}", ex.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ cancel

    /**
     * Cancels a confirmed or waitlisted booking and promotes eligible waiting requests.
     *
     * @throws InvalidRequestException           missing identifiers or over-long reason (400)
     * @throws ResourceNotFoundException         booking missing, or not owned by a non-admin caller (404)
     * @throws InvalidStateTransitionException   booking is neither CONFIRMED nor WAITLISTED (409)
     * @throws BusinessRuleViolationException    booking has already ended (422)
     */
    public BookingView cancelBooking(CancelBookingCommand command) {
        if (command == null) {
            throw new InvalidRequestException("A cancellation request is required.");
        }
        requireActorFields(command.bookingId(), command.actorId(), command.actorRole(), command.reason());

        return executor.execute("booking.cancel", () -> {
            User actor = requireCurrentUser(command.actorId(), command.actorRole());
            LockedBooking locked = lockService.lockBookingWithFacility(command.bookingId());
            Booking booking = locked.booking();

            requireOwnerOrAdmin(actor, booking);
            if (!booking.getStatus().canTransitionTo(BookingStatus.CANCELLED)) {
                throw new InvalidStateTransitionException(booking.getStatus(), BookingStatus.CANCELLED);
            }
            if (booking.endDateTime().isBefore(LocalDateTime.now(clock))) {
                throw new BusinessRuleViolationException("A booking that has already ended cannot be cancelled.");
            }

            String reason = blankToNull(command.reason());
            booking.cancel(limit(reason, MAX_REASON_LENGTH));
            Booking saved = bookingDataService.save(booking);

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("ownerUserId", saved.getUser().getId());
            metadata.put("cancelledByOwner", saved.getUser().getId().equals(actor.getId()));
            metadata.put("facilityId", saved.getFacility().getId());
            metadata.put("date", saved.getBookingDate().toString());
            metadata.put("startTime", saved.getStartTime().toString());
            metadata.put("endTime", saved.getEndTime().toString());
            auditService.record(actor.getId(), AuditAction.BOOKING_CANCELLED, AuditLog.ENTITY_BOOKING,
                    saved.getId(), reason, auditService.toMetadata(metadata));
            promoteWaitlist(locked.facility(), saved.getBookingDate());
            return BookingView.from(saved);
        });
    }

    // ------------------------------------------------------------------ reschedule

    /**
     * Moves a confirmed booking to a new date and time on the same facility. The booking's own current
     * slot is ignored when checking conflicts. No priority override is possible when rescheduling.
     *
     * @throws InvalidRequestException           missing identifiers, over-long reason, or unchanged slot (400)
     * @throws ResourceNotFoundException         booking missing, or not owned by a non-admin caller (404)
     * @throws InvalidStateTransitionException   booking is not CONFIRMED (409)
     * @throws BusinessRuleViolationException    booking already started, or the new slot breaks a rule (422)
     * @throws com.campus.scheduling.common.exception.BookingConflictException new slot taken (409)
     */
    public BookingView rescheduleBooking(RescheduleBookingCommand command) {
        if (command == null) {
            throw new InvalidRequestException("A reschedule request is required.");
        }
        requireActorFields(command.bookingId(), command.actorId(), command.actorRole(), command.reason());

        return executor.execute("booking.reschedule", () -> {
            User actor = requireCurrentUser(command.actorId(), command.actorRole());
            LockedBooking locked = lockService.lockBookingWithFacility(command.bookingId());
            Booking booking = locked.booking();
            Facility facility = locked.facility();

            requireOwnerOrAdmin(actor, booking);
            if (booking.getStatus() != BookingStatus.CONFIRMED) {
                throw new InvalidStateTransitionException(
                        "Only CONFIRMED bookings can be rescheduled; this booking is " + booking.getStatus() + ".");
            }
            if (booking.startDateTime().isBefore(LocalDateTime.now(clock))) {
                throw new BusinessRuleViolationException("A booking that has already started cannot be rescheduled.");
            }

            SchedulingRequest request = new SchedulingRequest(
                    actor.getId(), actor.getRole(), facility.getId(),
                    command.newDate(), command.newStartTime(), command.newEndTime(),
                    booking.getParticipantCount(), booking.getCategory(), booking.getPurpose(),
                    false, null, booking.getId());
            TimeInterval target = requestValidator.requireValid(request).interval();

            if (booking.getBookingDate().equals(command.newDate())
                    && booking.getStartTime().equals(target.start())
                    && booking.getEndTime().equals(target.end())) {
                throw new InvalidRequestException("The new slot is the same as the current one.");
            }

            SlotInspection inspection = consistencyChecker.inspect(
                    facility, command.newDate(), target.start(), target.end(), booking.getId());
            AllocationDecision decision = allocationDecider.decide(request, facility, inspection);
            if (!decision.isAllocated()) {
                throw AllocationRejections.toException(decision);
            }

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("facilityId", facility.getId());
            metadata.put("fromDate", booking.getBookingDate().toString());
            metadata.put("fromStartTime", booking.getStartTime().toString());
            metadata.put("fromEndTime", booking.getEndTime().toString());
            metadata.put("toDate", command.newDate().toString());
            metadata.put("toStartTime", target.start().toString());
            metadata.put("toEndTime", target.end().toString());
            metadata.put("ownerUserId", booking.getUser().getId());

            java.time.LocalDate releasedDate = booking.getBookingDate();
            booking.reschedule(command.newDate(), target.start(), target.end());
            Booking saved = bookingDataService.save(booking);

            auditService.record(actor.getId(), AuditAction.BOOKING_RESCHEDULED, AuditLog.ENTITY_BOOKING,
                    saved.getId(), blankToNull(command.reason()), auditService.toMetadata(metadata));
            promoteWaitlist(facility, releasedDate);
            return BookingView.from(saved);
        });
    }


    private void promoteWaitlist(Facility facility, java.time.LocalDate date) {
        List<Booking> waiting = bookings.findByFacilityIdAndBookingDateAndStatusOrderByPriorityWeightDescIdAsc(
                facility.getId(), date, BookingStatus.WAITLISTED);
        for (Booking queued : waiting) {
            User owner = queued.getUser();
            SchedulingRequest request = new SchedulingRequest(owner.getId(), owner.getRole(), facility.getId(),
                    date, queued.getStartTime(), queued.getEndTime(), queued.getParticipantCount(),
                    queued.getCategory(), queued.getPurpose(), false, null, null)
                    .withVerifiedInstitutionalEmail(owner.hasVerifiedInstitutionalEmail());
            if (!owner.isActive()) continue;
            try {
                requestValidator.requireValid(request);
            } catch (BusinessRuleViolationException | InvalidRequestException ex) {
                continue;
            }
            SlotInspection inspection = consistencyChecker.inspect(facility, date,
                    queued.getStartTime(), queued.getEndTime(), null);
            if (allocationDecider.decide(request, facility, inspection).isAllocated()) {
                queued.confirmFromWaitlist();
                bookingDataService.save(queued);
                auditService.record(owner.getId(), AuditAction.BOOKING_CREATED, AuditLog.ENTITY_BOOKING,
                        queued.getId(), "Promoted from waitlist", auditService.toMetadata(Map.of("status", "CONFIRMED")));
                events.publishEvent(new WaitlistedBookingConfirmed(queued.getId(), owner.getEmail(),
                        facility.getName(), queued.getBookingDate(), queued.getStartTime(), queued.getEndTime()));
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Loads the acting user and verifies the account is active and that its stored role still matches
     * the role claimed by the caller (a changed role means the token is out of date).
     */
    private User requireCurrentUser(Long userId, Role claimedRole) {
        User user;
        try {
            user = userDataService.getById(userId);
        } catch (ResourceNotFoundException ex) {
            throw new OperationNotPermittedException("Your account could not be found.");
        }
        if (!user.isActive()) {
            throw new OperationNotPermittedException("Your account is not active.");
        }
        if (user.getRole() != claimedRole) {
            throw new OperationNotPermittedException("Your permissions have changed. Please sign in again.");
        }
        return user;
    }

    /**
     * Admins may act on any booking; everyone else only on their own. A non-owner gets "not found",
     * so booking ids cannot be probed.
     */
    private static void requireOwnerOrAdmin(User actor, Booking booking) {
        if (actor.getRole().isAdmin()) {
            return;
        }
        if (!booking.getUser().getId().equals(actor.getId())) {
            throw new ResourceNotFoundException("Booking", booking.getId());
        }
    }

    private static void requireActorFields(Long bookingId, Long actorId, Role actorRole, String reason) {
        if (bookingId == null || actorId == null || actorRole == null) {
            throw new InvalidRequestException("A booking and an authenticated user are required.");
        }
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new InvalidRequestException("The reason must be at most " + MAX_REASON_LENGTH + " characters.");
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String limit(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /**
     * Outcome of one create attempt: exactly one of the two fields is non-null.
     */
    private record CreateAttempt(BookingWorkflowResult result, AllocationDecision rejection) {
    }
}