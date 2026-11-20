package com.campus.scheduling.engine.os.concurrency;

import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;

/**
 * A booking together with its facility, both locked by the current transaction.
 * The booking's state was read after the locks were acquired, so it is current.
 */
public record LockedBooking(Facility facility, Booking booking) {
}