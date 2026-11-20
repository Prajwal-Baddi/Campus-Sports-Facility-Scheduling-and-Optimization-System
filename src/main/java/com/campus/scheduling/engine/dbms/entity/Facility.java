package com.campus.scheduling.engine.dbms.entity;

import java.time.LocalTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.campus.scheduling.common.enums.SportType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Campus sports facility (E4). Opening and closing times are campus-local wall-clock times
 * that apply every day of the week.
 */
@Entity
@Table(name = "facilities")
public class Facility extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "sport_type", nullable = false, length = 30)
    private SportType sportType;

    @NotBlank
    @Size(max = 255)
    @Column(name = "location", nullable = false, length = 255)
    private String location;

    @Min(1)
    @Column(name = "capacity", nullable = false)
    private int capacity;

    @NotNull
    @Column(name = "opening_time", nullable = false)
    private LocalTime openingTime;

    @NotNull
    @Column(name = "closing_time", nullable = false)
    private LocalTime closingTime;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Size(max = 1000)
    @Column(name = "restrictions", length = 1000)
    private String restrictions;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Facility() {
        // required by JPA
    }

    public Facility(String name, SportType sportType, String location, int capacity,
                    LocalTime openingTime, LocalTime closingTime, String restrictions) {
        this.name = name;
        this.sportType = sportType;
        this.location = location;
        this.capacity = capacity;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
        this.restrictions = restrictions;
        this.active = true;
    }

    @AssertTrue(message = "Opening time must be before closing time.")
    public boolean isOperatingWindowValid() {
        return openingTime == null || closingTime == null || openingTime.isBefore(closingTime);
    }

    /**
     * @return true if the half-open interval [start, end) lies entirely within operating hours
     */
    public boolean isOpenDuring(LocalTime start, LocalTime end) {
        return !start.isBefore(openingTime) && !end.isAfter(closingTime);
    }

    /**
     * @return true if the given number of participants fits within the facility capacity
     */
    public boolean canHost(int participants) {
        return participants >= 1 && participants <= capacity;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public SportType getSportType() {
        return sportType;
    }

    public void setSportType(SportType sportType) {
        this.sportType = sportType;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public LocalTime getOpeningTime() {
        return openingTime;
    }

    public void setOpeningTime(LocalTime openingTime) {
        this.openingTime = openingTime;
    }

    public LocalTime getClosingTime() {
        return closingTime;
    }

    public void setClosingTime(LocalTime closingTime) {
        this.closingTime = closingTime;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getRestrictions() {
        return restrictions;
    }

    public void setRestrictions(String restrictions) {
        this.restrictions = restrictions;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Facility other)) {
            return false;
        }
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Facility.class.hashCode();
    }
}