package com.campus.scheduling.engine.dbms.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Maintenance window for a facility (E4). The window is the half-open range
 * {@code [startDateTime, endDateTime)} in campus-local time.
 */
@Entity
@Table(name = "maintenance_periods")
public class MaintenancePeriod extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @NotNull
    @Column(name = "start_date_time", nullable = false)
    private LocalDateTime startDateTime;

    @NotNull
    @Column(name = "end_date_time", nullable = false)
    private LocalDateTime endDateTime;

    @NotBlank
    @Size(max = 500)
    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    protected MaintenancePeriod() {
        // required by JPA
    }

    public MaintenancePeriod(Facility facility, LocalDateTime startDateTime,
                             LocalDateTime endDateTime, String reason) {
        this.facility = facility;
        this.startDateTime = startDateTime;
        this.endDateTime = endDateTime;
        this.reason = reason;
    }

    @AssertTrue(message = "Maintenance start must be before its end.")
    public boolean isPeriodValid() {
        return startDateTime == null || endDateTime == null || startDateTime.isBefore(endDateTime);
    }

    /**
     * @return true if this window overlaps the half-open booking interval [start, end) on {@code date}
     */
    public boolean overlapsBooking(LocalDate date, LocalTime start, LocalTime end) {
        LocalDateTime bookingStart = date.atTime(start);
        LocalDateTime bookingEnd = date.atTime(end);
        return bookingStart.isBefore(endDateTime) && startDateTime.isBefore(bookingEnd);
    }

    public Long getId() {
        return id;
    }

    public Facility getFacility() {
        return facility;
    }

    public LocalDateTime getStartDateTime() {
        return startDateTime;
    }

    public void setStartDateTime(LocalDateTime startDateTime) {
        this.startDateTime = startDateTime;
    }

    public LocalDateTime getEndDateTime() {
        return endDateTime;
    }

    public void setEndDateTime(LocalDateTime endDateTime) {
        this.endDateTime = endDateTime;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MaintenancePeriod other)) {
            return false;
        }
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return MaintenancePeriod.class.hashCode();
    }
}