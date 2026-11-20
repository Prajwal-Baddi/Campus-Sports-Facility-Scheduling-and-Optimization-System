package com.campus.scheduling.engine.daa.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.response.ApiError.FieldViolation;
import com.campus.scheduling.engine.daa.model.RequestAnalysis;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.model.TimeInterval;

/**
 * E2 request analysis and validation.
 *
 * <ul>
 *   <li>Missing or malformed fields produce field violations (HTTP 400).</li>
 *   <li>Well-formed requests that break a rule (slot alignment, duration limits, time in the past,
 *       beyond the advance-booking window) produce rule violations (HTTP 422).</li>
 * </ul>
 */
@Service
public class RequestValidator {

    private static final int MAX_PURPOSE_LENGTH = 255;
    private static final int MAX_OVERRIDE_REASON_LENGTH = 500;

    private final SchedulingProperties properties;
    private final Clock clock;

    public RequestValidator(SchedulingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Analyses a request without throwing, so callers such as the alternatives service can report
     * every problem at once.
     */
    public RequestAnalysis analyze(SchedulingRequest request) {
        List<FieldViolation> invalid = new ArrayList<>();
        List<String> rules = new ArrayList<>();

        if (request == null) {
            invalid.add(new FieldViolation("request", "A scheduling request is required."));
            return new RequestAnalysis(null, invalid, rules);
        }

        requirePresent(request.requesterId(), "requesterId", "The requester is required.", invalid);
        requirePresent(request.requesterRole(), "requesterRole", "The requester role is required.", invalid);
        requirePresent(request.facilityId(), "facilityId", "A facility is required.", invalid);
        requirePresent(request.date(), "date", "A booking date is required.", invalid);
        requirePresent(request.startTime(), "startTime", "A start time is required.", invalid);
        requirePresent(request.endTime(), "endTime", "An end time is required.", invalid);
        requirePresent(request.category(), "category", "A booking category is required.", invalid);

        if (request.participantCount() == null || request.participantCount() < 1) {
            invalid.add(new FieldViolation("participantCount", "At least one participant is required."));
        }
        if (request.purpose() != null && request.purpose().length() > MAX_PURPOSE_LENGTH) {
            invalid.add(new FieldViolation("purpose",
                    "The purpose must be at most " + MAX_PURPOSE_LENGTH + " characters."));
        }
        if (request.overrideReason() != null && request.overrideReason().length() > MAX_OVERRIDE_REASON_LENGTH) {
            invalid.add(new FieldViolation("overrideReason",
                    "The override reason must be at most " + MAX_OVERRIDE_REASON_LENGTH + " characters."));
        }

        LocalTime start = request.startTime();
        LocalTime end = request.endTime();
        TimeInterval interval = null;
        if (start != null && end != null) {
            if (start.isBefore(end)) {
                interval = new TimeInterval(start, end);
            } else {
                invalid.add(new FieldViolation("endTime", "The end time must be after the start time."));
            }
        }

        checkAlignment(start, end, rules);
        checkDuration(interval, rules);
        checkTiming(request.date(), start, rules);

        return new RequestAnalysis(interval, invalid, rules);
    }

    /**
     * Analyses the request and throws if it is not acceptable.
     *
     * @return the analysis, whose {@link RequestAnalysis#interval()} is then guaranteed non-null
     * @throws InvalidRequestException        if fields are missing or malformed (HTTP 400)
     * @throws BusinessRuleViolationException if a scheduling rule is broken (HTTP 422)
     */
    public RequestAnalysis requireValid(SchedulingRequest request) {
        RequestAnalysis analysis = analyze(request);
        if (!analysis.isWellFormed()) {
            throw new InvalidRequestException("The scheduling request contains invalid data.",
                    analysis.invalidFields());
        }
        if (!analysis.ruleViolations().isEmpty()) {
            throw new BusinessRuleViolationException(String.join(" ", analysis.ruleViolations()));
        }
        return analysis;
    }

    private void checkAlignment(LocalTime start, LocalTime end, List<String> rules) {
        boolean startOk = start == null || isAligned(start);
        boolean endOk = end == null || isAligned(end);
        if (!startOk || !endOk) {
            rules.add("Start and end times must fall on " + properties.slotGranularityMinutes()
                    + "-minute boundaries.");
        }
    }

    private boolean isAligned(LocalTime time) {
        int minuteOfDay = time.getHour() * 60 + time.getMinute();
        return time.getSecond() == 0 && time.getNano() == 0
                && minuteOfDay % properties.slotGranularityMinutes() == 0;
    }

    private void checkDuration(TimeInterval interval, List<String> rules) {
        if (interval == null) {
            return;
        }
        long minutes = interval.durationMinutes();
        if (minutes < properties.minBookingDurationMinutes()) {
            rules.add("A booking must last at least " + properties.minBookingDurationMinutes() + " minutes.");
        } else if (minutes > properties.maxBookingDurationMinutes()) {
            rules.add("A booking may last at most " + properties.maxBookingDurationMinutes() + " minutes.");
        }
    }

    private void checkTiming(LocalDate date, LocalTime start, List<String> rules) {
        if (date == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (start != null && date.atTime(start).isBefore(now)) {
            rules.add("The requested start time has already passed.");
        }
        if (date.isAfter(now.toLocalDate().plusDays(properties.maxAdvanceBookingDays()))) {
            rules.add("Bookings can be made at most " + properties.maxAdvanceBookingDays() + " days in advance.");
        }
    }

    private static void requirePresent(Object value, String field, String message, List<FieldViolation> invalid) {
        if (value == null) {
            invalid.add(new FieldViolation(field, message));
        }
    }
}