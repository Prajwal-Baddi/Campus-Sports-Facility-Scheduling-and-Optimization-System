package com.campus.scheduling.engine.wt.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.wt.dto.PerformanceReport;
import com.campus.scheduling.engine.wt.service.PerformanceService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * E1 performance endpoint (system administrators only).
 */
@RestController
@RequestMapping("/api/v1/admin/performance")
@Tag(name = "Administration")
public class AdminPerformanceController {

    private final PerformanceService performanceService;

    public AdminPerformanceController(PerformanceService performanceService) {
        this.performanceService = performanceService;
    }

    @GetMapping
    @Operation(summary = "Transaction metrics and booking summaries (system administrators only)")
    public ApiResponse<PerformanceReport> performance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(performanceService.report(fromDate, toDate));
    }
}