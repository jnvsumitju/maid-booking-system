package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** A repeating slot, e.g. every weekday at 09:00 until the end of the month. */
@Component
public class RecurringBookingHandler implements BookingTypeHandler {

    private final Clock clock;

    public RecurringBookingHandler(Clock clock) {
        this.clock = clock;
    }

    @Override
    public BookingType supports() {
        return BookingType.RECURRING;
    }

    @Override
    public List<TimeSlot> resolveSlots(BookingRequestBO request) {
        RecurrenceRule rule = request.recurrence();
        if (rule == null) {
            throw new InvalidRequestException("recurring bookings require a recurrence rule");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        // A series that starts today may already have visits behind us; holding a slot in the
        // past would block inventory nobody can use, so those occurrences are dropped. The
        // response lists exactly what was booked, so the customer sees which dates they got.
        List<TimeSlot> slots = rule.expand().stream()
                .filter(slot -> slot.start().isAfter(now))
                .toList();
        if (slots.isEmpty()) {
            throw new InvalidRequestException("recurrence has no occurrence left in the future");
        }
        if (TimeSlot.anyOverlap(slots)) {
            throw new InvalidRequestException("recurrence produces overlapping slots");
        }
        return slots;
    }
}
