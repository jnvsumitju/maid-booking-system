package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.maid.ServiceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;

import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstantBookingHandlerTest {

    private final InstantBookingHandler handler =
            new InstantBookingHandler(clockAt(MONDAY.atTime(10, 0, 30)));

    private BookingRequestBO request(Duration duration, RecurrenceRule recurrence) {
        return new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING, BookingType.INSTANT,
                null, duration, recurrence);
    }

    @Test
    @DisplayName("handles instant bookings")
    void supportsInstant() {
        assertThat(handler.supports()).isEqualTo(BookingType.INSTANT);
    }

    @Test
    @DisplayName("the slot starts now, truncated to the minute")
    void startsNow() {
        List<TimeSlot> slots = handler.resolveSlots(request(null, null));

        assertThat(slots).containsExactly(
                new TimeSlot(MONDAY.atTime(10, 0), MONDAY.atTime(11, 0)));
    }

    @Test
    @DisplayName("an hour is the default length")
    void defaultsToOneHour() {
        assertThat(handler.resolveSlots(request(null, null)).getFirst().duration())
                .isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("a requested duration is honoured")
    void honoursRequestedDuration() {
        List<TimeSlot> slots = handler.resolveSlots(request(Duration.ofMinutes(90), null));

        assertThat(slots).containsExactly(
                new TimeSlot(MONDAY.atTime(10, 0), MONDAY.atTime(11, 30)));
    }

    @Test
    @DisplayName("a recurrence rule makes no sense for 'come now'")
    void rejectsRecurrence() {
        RecurrenceRule rule = new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY), LocalTime.of(9, 0),
                Duration.ofHours(2), MONDAY, MONDAY.plusDays(6));

        assertThatThrownBy(() -> handler.resolveSlots(request(null, rule)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("must not carry a recurrence");
    }

    @Test
    @DisplayName("a visit must last some time")
    void rejectsNonPositiveDuration() {
        assertThatThrownBy(() -> handler.resolveSlots(request(Duration.ZERO, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("duration must be positive");

        assertThatThrownBy(() -> handler.resolveSlots(request(Duration.ofHours(-1), null)))
                .isInstanceOf(InvalidRequestException.class);
    }
}
