package com.campus.scheduling.engine.dbms.entity;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.InvalidStateTransitionException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Facility reservation (E4). The booked interval is the half-open range
 * {@code [startTime, endTime)} on {@code bookingDate}; adjacent bookings do not conflict.
 *
 * <p>{@code activeSlotStart} equals {@code startTime} while the booking is {@code CONFIRMED}
 * and is {@code null} otherwise. A unique constraint on
 * {@code (facility_id, booking_date, active_slot_start)} is a database-level backstop against
 * duplicate confirmed bookings. Partial overlaps are prevented by the E3 facility-row lock.</p>
 */
@Entity
@Table(name = "bookings")
public class Booking extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @NotNull
    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @NotNull
    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @NotNull
    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Min(1)
    @Column(name = "participant_count", nullable = false)
    private int participantCount;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 30)
    private BookingCategory category;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    /** Priority weight captured when the booking was made (from the configured category weights). */
    @Min(0)
    @Column(name = "priority_weight", nullable = false)
    private int priorityWeight;

    /** Identifies the policy that produced the priority, for example the configured weight set or an override. */
    @Size(max = 100)
    @Column(name = "policy_reference", length = 100)
    private String policyReference;

    @Size(max = 255)
    @Column(name = "purpose", length = 255)
    private String purpose;

    /** Reason recorded when the booking was cancelled, displaced, completed or marked as a no-show. */
    @Size(max = 500)
    @Column(name = "status_reason", length = 500)
    private String statusReason;

    @Column(name = "active_slot_start")
    private LocalTime activeSlotStart;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Booking() {
        // required by JPA
    }

    public Booking(User user, Facility facility, LocalDate bookingDate, LocalTime startTime,
                   LocalTime endTime, int participantCount, BookingCategory category,
                   int priorityWeight, String policyReference, String purpose) {
        this.user = user;
        this.facility = facility;
        this.bookingDate = bookingDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.participantCount = participantCount;
        this.category = category;
        this.priorityWeight = priorityWeight;
        this.policyReference = policyReference;
        this.purpose = purpose;
        this.status = BookingStatus.CONFIRMED;
        refreshActiveSlotKey();
    }

    // ------------------------------------------------------------------ validation

    @AssertTrue(message = "Start time must be before end time.")
    public boolean isTimeRangeValid() {
        return startTime == null || endTime == null || startTime.isBefore(endTime);
    }

    // ------------------------------------------------------------------ domain behaviour

    /**
     * Cancels this booking and releases its slot.
     *
     * @throws InvalidStateTransitionException if the booking is not {@code CONFIRMED}
     */
    public void waitlist() {
        status = BookingStatus.WAITLISTED;
        refreshActiveSlotKey();
    }

    public void confirmFromWaitlist() {
        transitionTo(BookingStatus.CONFIRMED);
        statusReason = null;
    }

    public void cancel(String reason) {
        transitionTo(BookingStatus.CANCELLED);
        this.statusReason = reason;
    }

    /**
     * Marks this booking as displaced by an audited priority override and releases its slot.
     *
     * @throws InvalidStateTransitionException if the booking is not {@code CONFIRMED}
     */
    public void displace(String reason) {
        transitionTo(BookingStatus.DISPLACED);
        this.statusReason = reason;
    }

    /**
     * Records that this booking took place. The booking no longer blocks its slot.
     *
     * @param note optional explanation, may be {@code null}
     * @throws InvalidStateTransitionException if the booking is not {@code CONFIRMED}
     */
    public void complete(String note) {
        transitionTo(BookingStatus.COMPLETED);
        this.statusReason = note;
    }

    /**
     * Records that this booking was not used. The booking no longer blocks its slot.
     *
     * @param note optional explanation, may be {@code null}
     * @throws InvalidStateTransitionException if the booking is not {@code CONFIRMED}
     */
    public void markNoShow(String note) {
        transitionTo(BookingStatus.NO_SHOW);
        this.statusReason = note;
    }

    /**
     * Moves this confirmed booking to a new date and time in place. The caller (E3) must already
     * hold the facility lock and have verified that the new slot is conflict-free.
     *
     * @throws InvalidStateTransitionException if the booking is not {@code CONFIRMED}
     * @throws InvalidRequestException         if the new date or time range is missing or inverted
     */
    public void reschedule(LocalDate newDate, LocalTime newStart, LocalTime newEnd) {
        if (!status.blocksSlot()) {
            throw new InvalidStateTransitionException(
                    "Only CONFIRMED bookings can be rescheduled; this booking is " + status + ".");
        }
        if (newDate == null || newStart == null || newEnd == null || !newStart.isBefore(newEnd)) {
            throw new InvalidRequestException(
                    "Rescheduling requires a date and a start time that is before the end time.");
        }
        this.bookingDate = newDate;
        this.startTime = newStart;
        this.endTime = newEnd;
        refreshActiveSlotKey();
    }

    public long durationMinutes() {
        return Duration.between(startTime, endTime).toMinutes();
    }

    public LocalDateTime startDateTime() {
        return bookingDate.atTime(startTime);
    }

    public LocalDateTime endDateTime() {
        return bookingDate.atTime(endTime);
    }

    private void transitionTo(BookingStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException(status, target);
        }
        this.status = target;
        refreshActiveSlotKey();
    }

    private void refreshActiveSlotKey() {
        this.activeSlotStart = (status != null && status.blocksSlot()) ? startTime : null;
    }

    @PrePersist
    @PreUpdate
    void syncActiveSlotKey() {
        refreshActiveSlotKey();
    }

    // ------------------------------------------------------------------ accessors

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Facility getFacility() {
        return facility;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public int getParticipantCount() {
        return participantCount;
    }

    public void setParticipantCount(int participantCount) {
        this.participantCount = participantCount;
    }

    public BookingCategory getCategory() {
        return category;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public int getPriorityWeight() {
        return priorityWeight;
    }

    public String getPolicyReference() {
        return policyReference;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public LocalTime getActiveSlotStart() {
        return activeSlotStart;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Booking other)) {
            return false;
        }
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Booking.class.hashCode();
    }
}