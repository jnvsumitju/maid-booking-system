package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.InvalidRequestException;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * "Every weekday at 09:00 for 2 hours, from 1 Dec to 31 Dec".
 * Expansion is bounded so a careless request cannot generate unbounded inventory holds.
 */
public record RecurrenceRule(Set<DayOfWeek> days,
                             LocalTime startTime,
                             Duration duration,
                             LocalDate from,
                             LocalDate until) {

    public static final int MAX_OCCURRENCES = 60;

    public RecurrenceRule {
        if (days == null || days.isEmpty()) {
            throw new InvalidRequestException("recurrence must specify at least one day of week");
        }
        days = EnumSet.copyOf(days);
        Objects.requireNonNull(startTime, "startTime");
        Objects.requireNonNull(duration, "duration");
        if (duration.isZero() || duration.isNegative()) {
            throw new InvalidRequestException("recurrence duration must be positive");
        }
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(until, "until");
        if (until.isBefore(from)) {
            throw new InvalidRequestException("recurrence 'until' must not precede 'from'");
        }
    }

    public List<TimeSlot> expand() {
        List<TimeSlot> slots = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(until); date = date.plusDays(1)) {
            if (!days.contains(date.getDayOfWeek())) {
                continue;
            }
            slots.add(TimeSlot.of(date.atTime(startTime), duration));
            if (slots.size() > MAX_OCCURRENCES) {
                throw new InvalidRequestException(
                        "recurring booking would exceed " + MAX_OCCURRENCES + " occurrences; shorten the date range");
            }
        }
        if (slots.isEmpty()) {
            throw new InvalidRequestException("recurrence matches no date in the given range");
        }
        return slots;
    }
}
