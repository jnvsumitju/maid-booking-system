package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/** One visit at a specific future date and time. */
@Component
public class ScheduledBookingHandler implements BookingTypeHandler {

    private final Clock clock;

    public ScheduledBookingHandler(Clock clock) {
        this.clock = clock;
    }

    @Override
    public BookingType supports() {
        return BookingType.SCHEDULED;
    }

    @Override
    public List<TimeSlot> resolveSlots(BookingRequestBO request) {
        if (request.startAt() == null) {
            throw new InvalidRequestException("scheduled bookings require startAt");
        }
        if (request.recurrence() != null) {
            throw new InvalidRequestException("scheduled bookings must not carry a recurrence rule");
        }
        Duration duration = request.duration();
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new InvalidRequestException("scheduled bookings require a positive duration");
        }
        if (!request.startAt().isAfter(LocalDateTime.now(clock))) {
            throw new InvalidRequestException("startAt must be in the future; use an INSTANT booking for now");
        }
        return List.of(TimeSlot.of(request.startAt(), duration));
    }
}
