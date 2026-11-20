package com.campus.scheduling.engine.wt.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.wt.dto.CreateMaintenanceRequest;
import com.campus.scheduling.engine.wt.dto.MaintenanceResponse;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.AdminMaintenanceService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * E1 administrative maintenance endpoint.
 */
@RestController
@RequestMapping("/api/v1/admin/facilities")
@Tag(name = "Administration")
public class AdminMaintenanceController {

    private final AdminMaintenanceService adminMaintenanceService;

    public AdminMaintenanceController(AdminMaintenanceService adminMaintenanceService) {
        this.adminMaintenanceService = adminMaintenanceService;
    }

    @PostMapping("/{id}/maintenance")
    @Operation(summary = "Schedule a maintenance window; existing overlapping bookings are reported, not cancelled")
    public ResponseEntity<ApiResponse<MaintenanceResponse>> schedule(
            @PathVariable Long id,
            @Valid @RequestBody CreateMaintenanceRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        MaintenanceResponse created = adminMaintenanceService.schedule(id, request, principal.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }
}