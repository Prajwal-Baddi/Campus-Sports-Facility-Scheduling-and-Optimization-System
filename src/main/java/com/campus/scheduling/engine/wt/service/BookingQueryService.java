
package com.campus.scheduling.engine.wt.service;

import java.time.LocalDate;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.query.BookingSearchCriteria;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.wt.dto.BookingResponse;

/**
 * E1 read services for bookings.
 */
@Service
@Transactional(readOnly = true)
public class BookingQueryService {

    private final BookingDataService bookingDataService;

    public BookingQueryService(BookingDataService bookingDataService) {
        this.bookingDataService = bookingDataService;
    }

    /**
     * @throws ResourceNotFoundException if the booking does not exist, or belongs to someone else and the
     *                                   caller is not an administrator (404, so ids cannot be probed)
     */
    public BookingResponse get(Long bookingId, Long requesterId, Role requesterRole) {
        Booking booking = bookingDataService.getDetailedById(bookingId);
        if (!requesterRole.isAdmin() && !booking.getUser().getId().equals(requesterId)) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        return BookingResponse.from(booking);
    }

    /**
     * The caller's own bookings, optionally filtered by status and an inclusive date range.
     */
    public PageResponse<BookingResponse> mine(Long userId, BookingStatus status, LocalDate fromDate,
                                              LocalDate toDate, Pageable pageable) {
        BookingSearchCriteria criteria = BookingSearchCriteria.forUser(userId, status, fromDate, toDate);
        return PageResponse.from(bookingDataService.search(criteria, pageable), BookingResponse::from);
    }

    /**
     * Administrative search over all bookings.
     */
    public PageResponse<BookingResponse> search(BookingSearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(bookingDataService.search(criteria, pageable), BookingResponse::from);
    }
}
