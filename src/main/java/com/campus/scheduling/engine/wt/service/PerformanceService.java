package com.campus.scheduling.engine.wt.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.response.ApiError.FieldViolation;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.wt.dto.OperationMetrics;
import com.campus.scheduling.engine.wt.dto.PerformanceReport;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Performance evaluation support: E3 transaction metrics and E4 scheduling summaries.
 */
@Service
public class PerformanceService {

    /** Must equal {@code TransactionalExecutor.OUTCOME_METRIC}. */
    static final String OUTCOME_METRIC = "campus.scheduling.transactions";
    /** Must equal {@code TransactionalExecutor.DURATION_METRIC}. */
    static final String DURATION_METRIC = "campus.scheduling.transactions.duration";

    static final int MAX_RANGE_DAYS = 366;

    private static final String METRICS_SCOPE =
            "Operation metrics cover this application instance since it started; they reset on restart.";

    private final MeterRegistry meterRegistry;
    private final BookingDataService bookingDataService;
    private final SchedulingProperties properties;
    private final Clock clock;

    public PerformanceService(MeterRegistry meterRegistry,
                              BookingDataService bookingDataService,
                              SchedulingProperties properties,
                              Clock clock) {
        this.meterRegistry = meterRegistry;
        this.bookingDataService = bookingDataService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param fromDate start of the booking-summary range, or {@code null} for today
     * @param toDate   end of the range (inclusive), or {@code null} for {@code fromDate} plus the
     *                 advance-booking window
     * @throws InvalidRequestException if the range is inverted or longer than 366 days (400)
     */
    public PerformanceReport report(LocalDate fromDate, LocalDate toDate) {
        LocalDate start = fromDate == null ? LocalDate.now(clock) : fromDate;
        LocalDate end = toDate == null ? start.plusDays(properties.maxAdvanceBookingDays()) : toDate;
        if (end.isBefore(start)) {
            throw new InvalidRequestException("The end of the date range must not be before its start.",
                    List.of(new FieldViolation("toDate", "Must not be before fromDate.")));
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_RANGE_DAYS) {
            throw new InvalidRequestException("The date range may span at most " + MAX_RANGE_DAYS + " days.",
                    List.of(new FieldViolation("toDate", "Range too long.")));
        }

        return new PerformanceReport(
                clock.instant(),
                METRICS_SCOPE,
                operationMetrics(),
                start,
                end,
                bookingDataService.countByStatus(start, end),
                bookingDataService.countConfirmedByFacility(start, end),
                bookingDataService.countConfirmedByCategory(start, end));
    }

    private List<OperationMetrics> operationMetrics() {
        Map<String, Accumulator> byOperation = new TreeMap<>();

        for (Counter counter : meterRegistry.find(OUTCOME_METRIC).counters()) {
            String operation = counter.getId().getTag("operation");
            String outcome = counter.getId().getTag("outcome");
            if (operation == null || outcome == null) {
                continue;
            }
            long value = Math.round(counter.count());
            Accumulator acc = byOperation.computeIfAbsent(operation, key -> new Accumulator());
            switch (outcome) {
                case "success" -> acc.succeeded += value;
                case "failed" -> acc.failed += value;
                case "retried" -> acc.retried += value;
                case "exhausted" -> acc.exhausted += value;
                default -> { /* unknown outcome: ignored */ }
            }
        }

        for (Timer timer : meterRegistry.find(DURATION_METRIC).timers()) {
            String operation = timer.getId().getTag("operation");
            if (operation == null) {
                continue;
            }
            Accumulator acc = byOperation.computeIfAbsent(operation, key -> new Accumulator());
            acc.executions += timer.count();
            acc.totalMillis += timer.totalTime(TimeUnit.MILLISECONDS);
            acc.maxMillis = Math.max(acc.maxMillis, timer.max(TimeUnit.MILLISECONDS));
        }

        List<OperationMetrics> result = new ArrayList<>(byOperation.size());
        byOperation.forEach((operation, acc) -> {
            double mean = acc.executions == 0 ? 0.0 : acc.totalMillis / acc.executions;
            result.add(new OperationMetrics(operation, acc.succeeded, acc.failed, acc.retried, acc.exhausted,
                    acc.executions, round(mean), round(acc.maxMillis), round(acc.totalMillis)));
        });
        return result;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static final class Accumulator {
        private long succeeded;
        private long failed;
        private long retried;
        private long exhausted;
        private long executions;
        private double totalMillis;
        private double maxMillis;
    }
}