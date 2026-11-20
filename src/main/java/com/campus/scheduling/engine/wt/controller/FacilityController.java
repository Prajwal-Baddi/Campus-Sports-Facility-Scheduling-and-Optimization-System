package com.campus.scheduling.engine.wt.controller;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.dbms.query.FacilitySearchCriteria;
import com.campus.scheduling.engine.wt.dto.FacilityAvailability;
import com.campus.scheduling.engine.wt.dto.FacilityResponse;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.FacilityQueryService;
import com.campus.scheduling.engine.wt.service.PageRequestFactory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * E1 facility browsing endpoints. Non-admin users only see active facilities.
 */
@RestController
@RequestMapping("/api/v1/facilities")
@Tag(name = "Facilities")
public class FacilityController {

    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "name", "name",
            "sportType", "sportType",
            "capacity", "capacity",
            "location", "location",
            "id", "id");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "name").and(Sort.by("id"));

    private final FacilityQueryService facilityQueryService;
    private final PageRequestFactory pageRequestFactory;

    public FacilityController(FacilityQueryService facilityQueryService, PageRequestFactory pageRequestFactory) {
        this.facilityQueryService = facilityQueryService;
        this.pageRequestFactory = pageRequestFactory;
    }

    @GetMapping
    @Operation(summary = "List facilities, with optional filters and paging")
    public ApiResponse<PageResponse<FacilityResponse>> list(
            @RequestParam(required = false) SportType sportType,
            @RequestParam(required = false) @Min(1) Integer minCapacity,
            @RequestParam(required = false) @Size(max = 100) String name,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        FacilitySearchCriteria criteria = principal.role().isAdmin()
                ? new FacilitySearchCriteria(sportType, active, minCapacity, name)
                : FacilitySearchCriteria.activeOnly(sportType, minCapacity, name);
        Pageable pageable = pageRequestFactory.create(page, size, sort, direction, SORTABLE_FIELDS, DEFAULT_SORT);
        return ApiResponse.ok(facilityQueryService.list(criteria, pageable));
    }

    @GetMapping("/availability")
    @Operation(summary = "Free time windows of facilities on a date")
    public ApiResponse<PageResponse<FacilityAvailability>> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long facilityId,
            @RequestParam(required = false) SportType sportType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        Pageable pageable = pageRequestFactory.create(page, size, sort, direction, SORTABLE_FIELDS, DEFAULT_SORT);
        return ApiResponse.ok(facilityQueryService.availability(
                date, facilityId, sportType, pageable, principal.role().isAdmin()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one facility")
    public ApiResponse<FacilityResponse> get(@PathVariable Long id,
                                             @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(facilityQueryService.get(id, principal.role().isAdmin()));
    }
}