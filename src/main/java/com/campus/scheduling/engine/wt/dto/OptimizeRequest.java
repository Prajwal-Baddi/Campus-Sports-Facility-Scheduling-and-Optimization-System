package com.campus.scheduling.engine.wt.dto;

import java.util.List;

import com.campus.scheduling.engine.daa.algorithm.BatchAllocationOptimizer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A batch of competing requests to plan. Nothing is booked.
 */
public record OptimizeRequest(
        @NotEmpty @Size(max = BatchAllocationOptimizer.MAX_ITEMS) List<@NotNull @Valid OptimizeItem> requests) {
}