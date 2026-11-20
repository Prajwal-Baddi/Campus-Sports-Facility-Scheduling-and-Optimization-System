package com.campus.scheduling.engine.wt.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.service.WaitlistDataService.Entry;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.wt.dto.CreateBookingRequest;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/waitlist")
public class WaitlistController {

    private final BookingWorkflowService workflow;

    public WaitlistController(BookingWorkflowService workflow) {
        this.workflow = workflow;
    }

    @PostMapping
    public ApiResponse<Entry> join(@Valid @RequestBody CreateBookingRequest request,
                                   @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(workflow.joinWaitlist(new SchedulingRequest(
                principal.id(), principal.role(), request.facilityId(), request.date(),
                request.startTime(), request.endTime(), request.participantCount(), request.category(),
                request.purpose(), false, null, null)));
    }

    @GetMapping("/my")
    public ApiResponse<List<Entry>> mine(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(workflow.listWaitlist(principal.id()));
    }

    @PatchMapping("/{id}/leave")
    public ResponseEntity<Void> leave(@PathVariable long id, @AuthenticationPrincipal AuthenticatedUser principal) {
        workflow.leaveWaitlist(id, principal.id());
        return ResponseEntity.noContent().build();
    }
}
