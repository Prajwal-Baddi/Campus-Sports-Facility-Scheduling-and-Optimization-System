package com.campus.scheduling.engine.wt.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.daa.dto.AlternativesResult;
import com.campus.scheduling.engine.daa.dto.BatchAllocationResult;
import com.campus.scheduling.engine.wt.dto.AlternativesRequest;
import com.campus.scheduling.engine.wt.dto.OptimizeRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.SchedulingApiService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * E1 scheduling endpoints. Both results are advisory: nothing is booked, and a suggested slot can be
 * taken before the user books it.
 */
@RestController
@RequestMapping("/api/v1/scheduling")
@Tag(name = "Scheduling")
public class SchedulingController {

    private final SchedulingApiService schedulingApiService;

    public SchedulingController(SchedulingApiService schedulingApiService) {
        this.schedulingApiService = schedulingApiService;
    }

    @PostMapping("/alternatives")
    @Operation(summary = "Ranked alternative slots and facilities for a requested slot")
    public ApiResponse<AlternativesResult> alternatives(@Valid @RequestBody AlternativesRequest request,
                                                        @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(schedulingApiService.alternatives(request, principal));
    }

    @PostMapping("/optimize")
    @Operation(summary = "Plan the best conflict-free allocation of a batch of requests (administrators only)")
    public ApiResponse<BatchAllocationResult> optimize(@Valid @RequestBody OptimizeRequest request,
                                                       @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(schedulingApiService.optimize(request, principal));
    }
}