package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.campus.scheduling.engine.dbms.query.BookingStatusCount;
import com.campus.scheduling.engine.dbms.query.CategoryBookingCount;
import com.campus.scheduling.engine.dbms.query.FacilityBookingCount;

/**
 * Scheduling performance and usage summary.
 *
 * @param generatedAt                  when the report was produced
 * @param metricsScope                 reminder of what the operation metrics cover
 * @param operations                   per-operation metrics of this instance
 * @param fromDate                     start of the booking-summary range (inclusive)
 * @param toDate                       end of the booking-summary range (inclusive)
 * @param bookingsByStatus             bookings per status in the range
 * @param confirmedBookingsByFacility  confirmed bookings per facility in the range
 * @param confirmedBookingsByCategory  confirmed bookings per category in the range
 */
public record PerformanceReport(
        Instant generatedAt,
        String metricsScope,
        List<OperationMetrics> operations,
        LocalDate fromDate,
        LocalDate toDate,
        List<BookingStatusCount> bookingsByStatus,
        List<FacilityBookingCount> confirmedBookingsByFacility,
        List<CategoryBookingCount> confirmedBookingsByCategory) {

    public PerformanceReport {
        operations = List.copyOf(operations);
        bookingsByStatus = List.copyOf(bookingsByStatus);
        confirmedBookingsByFacility = List.copyOf(confirmedBookingsByFacility);
        confirmedBookingsByCategory = List.copyOf(confirmedBookingsByCategory);
    }
}