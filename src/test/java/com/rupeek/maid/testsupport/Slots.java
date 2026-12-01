package com.rupeek.maid.testsupport;

import com.rupeek.maid.domain.TimeSlot;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Calendar anchors for tests. Fixed dates keep availability assertions independent of
 * the day the suite happens to run on.
 */
public final class Slots {

    public static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    public static final LocalDate TUESDAY = MONDAY.plusDays(1);
    public static final LocalDate SUNDAY = MONDAY.minusDays(1);

    private Slots() {
    }

    /** eg. {@code onMonday(10, 12)} is Monday 10:00-12:00. */
    public static TimeSlot onMonday(int fromHour, int toHour) {
        return on(MONDAY, fromHour, toHour);
    }

    public static TimeSlot on(LocalDate date, int fromHour, int toHour) {
        return new TimeSlot(date.atTime(LocalTime.of(fromHour, 0)), date.atTime(LocalTime.of(toHour, 0)));
    }

    /** A clock frozen at the given local time, so {@code LocalDateTime.now(clock)} is exactly it. */
    public static Clock clockAt(LocalDateTime instant) {
        ZoneId zone = ZoneId.systemDefault();
        return Clock.fixed(instant.atZone(zone).toInstant(), zone);
    }

    public static Clock clockAt(LocalDate date, int hour, int minute) {
        return clockAt(date.atTime(hour, minute));
    }
}
