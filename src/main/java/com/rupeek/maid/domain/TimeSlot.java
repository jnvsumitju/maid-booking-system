package com.rupeek.maid.domain;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Half open interval {@code [start, end)}.
 * Slots are assumed not to cross midnight, which keeps availability windows simple to work with
 * @param start start of the slot
 * @param end end of the slot (end itself not included)
 */
public record TimeSlot(LocalDateTime start, LocalDateTime end) {

    public TimeSlot {
        Objects.requireNonNull(start, "start can't be null");
        Objects.requireNonNull(end, "end can't be null");

        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("slot end must be after start: " + start + " -> " + end);
        }

        boolean sameDay = end.toLocalDate().equals(start.toLocalDate());
        boolean endsAtMidnight = end.equals(start.toLocalDate().plusDays(1).atStartOfDay());

        if (!sameDay && !endsAtMidnight) {
            throw new IllegalArgumentException("slot must not cross midnight: " + start + " -> " + end);
        }
    }

    public static TimeSlot of(LocalDateTime start, Duration duration) {
        return new TimeSlot(start, start.plus(duration));
    }

    public LocalDate date() {
        return start.toLocalDate();
    }

    public Duration duration() {
        return Duration.between(start, end);
    }

    public boolean hasEndedBy(LocalDateTime instant) {
        return !end.isAfter(instant);
    }

    /**
     * Half-open comparison: 9-11 and 11-13 do not overlap.
     */
    public boolean overlaps(TimeSlot other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    public static boolean anyOverlap(List<TimeSlot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            for (int j = i + 1; j < slots.size(); j++) {
                if (slots.get(i).overlaps(slots.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }
}
