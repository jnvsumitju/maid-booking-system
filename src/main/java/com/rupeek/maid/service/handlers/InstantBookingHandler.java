package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** "Come now": the slot starts at the current minute. */
@Component
public class InstantBookingHandler implements BookingTypeHandler {

    private static final Duration DEFAULT_DURATION = Duration.ofHours(1);

    private final Clock clock;

    public InstantBookingHandler(Clock clock) {
        this.clock = clock;
    }

    @Override
    public BookingType supports() {
        return BookingType.INSTANT;
    }

    @Override
    public List<TimeSlot> resolveSlots(BookingRequestBO request) {
        if (request.recurrence() != null) {
            throw new InvalidRequestException("instant bookings must not carry a recurrence rule");
        }
        Duration duration = request.duration() == null ? DEFAULT_DURATION : request.duration();
        requirePositive(duration);
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
        return List.of(TimeSlot.of(now, duration));
    }

    private void requirePositive(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            throw new InvalidRequestException("duration must be positive");
        }
    }
}
