package com.campus.scheduling.engine.wt.controller;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.dbms.query.AuditLogSearchCriteria;
import com.campus.scheduling.engine.wt.dto.AuditLogResponse;
import com.campus.scheduling.engine.wt.service.AuditQueryService;
import com.campus.scheduling.engine.wt.service.PageRequestFactory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;

/**
 * E1 audit-log endpoint (system administrators only).
 */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@Tag(name = "Administration")
public class AdminAuditController {

    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "occurredAt", "occurredAt",
            "action", "action",
            "entityType", "entityType",
            "id", "id");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

    private final AuditQueryService auditQueryService;
    private final PageRequestFactory pageRequestFactory;

    public AdminAuditController(AuditQueryService auditQueryService, PageRequestFactory pageRequestFactory) {
        this.auditQueryService = auditQueryService;
        this.pageRequestFactory = pageRequestFactory;
    }

    @GetMapping
    @Operation(summary = "Search the audit log (system administrators only)")
    public ApiResponse<PageResponse<AuditLogResponse>> search(
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) @Size(max = 50) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction) {
        AuditLogSearchCriteria criteria =
                new AuditLogSearchCriteria(actorId, action, entityType, entityId, from, to);
        Pageable pageable = pageRequestFactory.create(page, size, sort, direction, SORTABLE_FIELDS, DEFAULT_SORT);
        return ApiResponse.ok(auditQueryService.search(criteria, pageable));
    }
}