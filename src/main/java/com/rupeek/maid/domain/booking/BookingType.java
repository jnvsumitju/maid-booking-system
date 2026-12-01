package com.rupeek.maid.domain.booking;

public enum BookingType {
    /** Book a maid who is free right now. */
    INSTANT,
    /** Book a single slot at a specific future date and time. */
    SCHEDULED,
    /** A repeating slot, e.g. every weekday at 09:00. */
    RECURRING
}
