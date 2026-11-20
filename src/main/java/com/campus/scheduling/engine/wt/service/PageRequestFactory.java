package com.campus.scheduling.engine.wt.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.response.ApiError.FieldViolation;
import com.campus.scheduling.config.ApiProperties;

/**
 * Safe pagination and sorting for list endpoints (E1). Clients can only sort by fields the endpoint
 * explicitly exposes, so they cannot sort by arbitrary or sensitive properties.
 */
@Component
public class PageRequestFactory {

    private static final String TIE_BREAKER_PROPERTY = "id";

    private final ApiProperties properties;

    public PageRequestFactory(ApiProperties properties) {
        this.properties = properties;
    }

    /**
     * @param page           zero-based page index, or {@code null} for the first page
     * @param size           page size, or {@code null} for the default; values above the maximum are clamped
     * @param sortBy         public sort name, or {@code null} to use {@code defaultSort}
     * @param direction      {@code asc} or {@code desc} (case-insensitive), or {@code null} for ascending
     * @param sortableFields map from public sort name to entity property for this endpoint
     * @param defaultSort    sort applied when the client does not ask for one (include a unique tie-breaker)
     * @throws InvalidRequestException if the page, size, sort field or direction is invalid (HTTP 400)
     */
    public Pageable create(Integer page, Integer size, String sortBy, String direction,
                           Map<String, String> sortableFields, Sort defaultSort) {
        int pageNumber = page == null ? 0 : page;
        if (pageNumber < 0) {
            throw new InvalidRequestException("The page index must be zero or greater.",
                    List.of(new FieldViolation("page", "Must be zero or greater.")));
        }
        int pageSize = size == null ? properties.defaultPageSize() : size;
        if (pageSize < 1) {
            throw new InvalidRequestException("The page size must be at least 1.",
                    List.of(new FieldViolation("size", "Must be at least 1.")));
        }
        pageSize = Math.min(pageSize, properties.maxPageSize());
        return PageRequest.of(pageNumber, pageSize, resolveSort(sortBy, direction, sortableFields, defaultSort));
    }

    private Sort resolveSort(String sortBy, String direction, Map<String, String> sortableFields, Sort defaultSort) {
        if (sortBy == null || sortBy.isBlank()) {
            return defaultSort;
        }
        String property = sortableFields.get(sortBy.trim());
        if (property == null) {
            throw new InvalidRequestException("Sorting by '" + sortBy.trim() + "' is not supported. "
                    + "Allowed fields: " + String.join(", ", new TreeSet<>(sortableFields.keySet())) + ".",
                    List.of(new FieldViolation("sort", "Unsupported sort field.")));
        }
        Sort.Direction sortDirection = parseDirection(direction);
        Sort sort = Sort.by(sortDirection, property);
        return TIE_BREAKER_PROPERTY.equals(property)
                ? sort
                : sort.and(Sort.by(Sort.Direction.ASC, TIE_BREAKER_PROPERTY));
    }

    private static Sort.Direction parseDirection(String direction) {
        if (direction == null || direction.isBlank()) {
            return Sort.Direction.ASC;
        }
        return switch (direction.trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new InvalidRequestException("The sort direction must be 'asc' or 'desc'.",
                    List.of(new FieldViolation("direction", "Must be 'asc' or 'desc'.")));
        };
    }
}