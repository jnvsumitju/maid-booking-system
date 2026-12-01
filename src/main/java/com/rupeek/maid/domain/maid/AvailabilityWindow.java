package com.rupeek.maid.domain.maid;

import com.rupeek.maid.domain.TimeSlot;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

public record AvailabilityWindow(DayOfWeek day, LocalTime from, LocalTime to) {

    public AvailabilityWindow {
        Objects.requireNonNull(day, "day can't be null");
        Objects.requireNonNull(from, "from can't be null");
        Objects.requireNonNull(to, "to can't be null");

        if (!to.isAfter(from)) {
            throw new IllegalArgumentException("window end must be after start: " + from + " -> " + to);
        }
    }

    /**
     *  True when the slot lies on this window's day and inside [from, to].
     */
    public boolean covers(TimeSlot slot) {
        if (slot.start().getDayOfWeek() != day) {
            return false;
        }

        LocalDateTime windowStart = slot.date().atTime(from);
        LocalDateTime windowEnd = slot.date().atTime(to);

        return !slot.start().isBefore(windowStart) && !slot.end().isAfter(windowEnd);
    }
}
