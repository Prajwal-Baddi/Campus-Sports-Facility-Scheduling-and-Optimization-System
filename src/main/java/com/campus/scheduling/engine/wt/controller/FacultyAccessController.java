package com.campus.scheduling.engine.wt.controller;

import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.wt.dto.FacultyAccessResponse;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.FacultyAccessService;
import com.campus.scheduling.engine.wt.service.PageRequestFactory;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/admin/faculty-access")
@Tag(name = "Administration")
public class FacultyAccessController {

    private final FacultyAccessService service;
    private final PageRequestFactory pages;

    public FacultyAccessController(FacultyAccessService service, PageRequestFactory pages) {
        this.service = service;
        this.pages = pages;
    }

    @GetMapping
    public ApiResponse<PageResponse<FacultyAccessResponse>> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) @Size(max = 255) String search) {
        return ApiResponse.ok(service.list(search, pages.create(page, size, null, null, Map.of(),
                Sort.by("id"))));
    }

    @PatchMapping
    public ApiResponse<FacultyAccessResponse> decide(
            @Valid @RequestBody FacultyAccessRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(service.decide(request.email(), request.approved(), request.reason(), principal.id()));
    }

    public record FacultyAccessRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull Boolean approved,
            @NotBlank @Size(max = 500) String reason) {}
}
