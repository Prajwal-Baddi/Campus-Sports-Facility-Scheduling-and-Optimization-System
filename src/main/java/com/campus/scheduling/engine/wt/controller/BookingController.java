package com.campus.scheduling.engine.wt.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.query.BookingSearchCriteria;
import com.campus.scheduling.engine.os.service.BookingWorkflowResult;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.os.service.CancelBookingCommand;
import com.campus.scheduling.engine.os.service.RescheduleBookingCommand;
import com.campus.scheduling.engine.wt.dto.BookingResponse;
import com.campus.scheduling.engine.wt.dto.CancelBookingRequest;
import com.campus.scheduling.engine.wt.dto.CreateBookingRequest;
import com.campus.scheduling.engine.wt.dto.CreateBookingResponse;
import com.campus.scheduling.engine.wt.dto.RescheduleBookingRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.BookingQueryService;
import com.campus.scheduling.engine.wt.service.PageRequestFactory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * E1 booking endpoints. The acting user and role always come from the authenticated principal.
 */
@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bookings")
public class BookingController {

    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "date", "bookingDate",
            "startTime", "startTime",
            "status", "status",
            "createdAt", "createdAt",
            "id", "id");
    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.desc("bookingDate"), Sort.Order.desc("startTime"), Sort.Order.desc("id"));

    private final BookingWorkflowService bookingWorkflowService;
    private final BookingQueryService bookingQueryService;
    private final PageRequestFactory pageRequestFactory;

    public BookingController(BookingWorkflowService bookingWorkflowService,
                             BookingQueryService bookingQueryService,
                             PageRequestFactory pageRequestFactory) {
        this.bookingWorkflowService = bookingWorkflowService;
        this.bookingQueryService = bookingQueryService;
        this.pageRequestFactory = pageRequestFactory;
    }

    @PostMapping
    @Operation(summary = "Create a booking (optionally with an authorized priority override)")
    public ResponseEntity<ApiResponse<CreateBookingResponse>> create(
            @Valid @RequestBody CreateBookingRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        SchedulingRequest schedulingRequest = new SchedulingRequest(
                principal.id(), principal.role(), request.facilityId(), request.date(),
                request.startTime(), request.endTime(), request.participantCount(), request.category(),
                request.purpose(), Boolean.TRUE.equals(request.overrideRequested()),
                request.overrideReason(), null);
        BookingWorkflowResult result = bookingWorkflowService.createBooking(schedulingRequest);
        return ResponseEntity.created(URI.create("/api/v1/bookings/" + result.booking().id()))
                .body(ApiResponse.ok(CreateBookingResponse.from(result)));
    }

    @GetMapping("/my")
    @Operation(summary = "List the caller's own bookings")
    public ApiResponse<PageResponse<BookingResponse>> mine(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        Pageable pageable = pageRequestFactory.create(page, size, sort, direction, SORTABLE_FIELDS, DEFAULT_SORT);
        return ApiResponse.ok(bookingQueryService.mine(principal.id(), status, fromDate, toDate, pageable));
    }

    @GetMapping
    @Operation(summary = "Search all bookings (administrators only)")
    public ApiResponse<PageResponse<BookingResponse>> search(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long facilityId,
            @RequestParam(required = false) SportType sportType,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) BookingCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction) {
        BookingSearchCriteria criteria = new BookingSearchCriteria(
                userId, facilityId, sportType, status, category, fromDate, toDate);
        Pageable pageable = pageRequestFactory.create(page, size, sort, direction, SORTABLE_FIELDS, DEFAULT_SORT);
        return ApiResponse.ok(bookingQueryService.search(criteria, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one booking (owner or administrator)")
    public ApiResponse<BookingResponse> get(@PathVariable Long id,
                                            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(bookingQueryService.get(id, principal.id(), principal.role()));
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancel a confirmed booking (owner or administrator)")
    public ApiResponse<BookingResponse> cancel(@PathVariable Long id,
                                               @Valid @RequestBody(required = false) CancelBookingRequest request,
                                               @AuthenticationPrincipal AuthenticatedUser principal) {
        String reason = request == null ? null : request.reason();
        CancelBookingCommand command = new CancelBookingCommand(id, principal.id(), principal.role(), reason);
        return ApiResponse.ok(BookingResponse.from(bookingWorkflowService.cancelBooking(command)));
    }

    @PatchMapping("/{id}/reschedule")
    @Operation(summary = "Move a confirmed booking to a new date and time (owner or administrator)")
    public ApiResponse<BookingResponse> reschedule(@PathVariable Long id,
                                                   @Valid @RequestBody RescheduleBookingRequest request,
                                                   @AuthenticationPrincipal AuthenticatedUser principal) {
        RescheduleBookingCommand command = new RescheduleBookingCommand(id, principal.id(), principal.role(),
                request.newDate(), request.newStartTime(), request.newEndTime(), request.reason());
        return ApiResponse.ok(BookingResponse.from(bookingWorkflowService.rescheduleBooking(command)));
    }
}