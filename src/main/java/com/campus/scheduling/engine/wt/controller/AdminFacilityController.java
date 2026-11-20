package com.campus.scheduling.engine.wt.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.wt.dto.CreateFacilityRequest;
import com.campus.scheduling.engine.wt.dto.FacilityResponse;
import com.campus.scheduling.engine.wt.dto.UpdateFacilityRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.AdminFacilityService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * E1 administrative facility endpoints.
 */
@RestController
@RequestMapping("/api/v1/admin/facilities")
@Tag(name = "Administration")
public class AdminFacilityController {

    private final AdminFacilityService adminFacilityService;

    public AdminFacilityController(AdminFacilityService adminFacilityService) {
        this.adminFacilityService = adminFacilityService;
    }

    @PostMapping
    @Operation(summary = "Create a facility")
    public ResponseEntity<ApiResponse<FacilityResponse>> create(@Valid @RequestBody CreateFacilityRequest request,
                                                                @AuthenticationPrincipal AuthenticatedUser principal) {
        FacilityResponse created = adminFacilityService.create(request, principal.id());
        return ResponseEntity.created(URI.create("/api/v1/facilities/" + created.id()))
                .body(ApiResponse.ok(created));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Partially update a facility")
    public ApiResponse<FacilityResponse> update(@PathVariable Long id,
                                                @Valid @RequestBody UpdateFacilityRequest request,
                                                @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(adminFacilityService.update(id, request, principal.id()));
    }
}