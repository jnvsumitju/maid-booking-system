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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;

import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScheduledBookingHandlerTest {

    private static final LocalDateTime NOW = MONDAY.atTime(10, 0);

    private final ScheduledBookingHandler handler = new ScheduledBookingHandler(clockAt(NOW));

    private BookingRequestBO request(LocalDateTime startAt, Duration duration, RecurrenceRule recurrence) {
        return new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING, BookingType.SCHEDULED,
                startAt, duration, recurrence);
    }

    @Test
    @DisplayName("handles scheduled bookings")
    void supportsScheduled() {
        assertThat(handler.supports()).isEqualTo(BookingType.SCHEDULED);
    }

    @Test
    @DisplayName("turns a future start and a duration into one slot")
    void resolvesASingleSlot() {
        assertThat(handler.resolveSlots(request(TUESDAY.atTime(14, 0), Duration.ofHours(2), null)))
                .containsExactly(new TimeSlot(TUESDAY.atTime(14, 0), TUESDAY.atTime(16, 0)));
    }

    @Test
    @DisplayName("a scheduled booking needs a start time")
    void requiresStartAt() {
        assertThatThrownBy(() -> handler.resolveSlots(request(null, Duration.ofHours(2), null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("require startAt");
    }

    @Test
    @DisplayName("a scheduled booking needs a positive duration")
    void requiresPositiveDuration() {
        assertThatThrownBy(() -> handler.resolveSlots(request(TUESDAY.atTime(14, 0), null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("positive duration");

        assertThatThrownBy(() -> handler.resolveSlots(request(TUESDAY.atTime(14, 0), Duration.ZERO, null)))
                .isInstanceOf(InvalidRequestException.class);

        assertThatThrownBy(() -> handler.resolveSlots(
                request(TUESDAY.atTime(14, 0), Duration.ofHours(-2), null)))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("the past cannot be booked")
    void rejectsPastStart() {
        assertThatThrownBy(() -> handler.resolveSlots(
                request(MONDAY.atTime(9, 0), Duration.ofHours(2), null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("must be in the future");
    }

    @Test
    @DisplayName("'right now' is an instant booking, not a scheduled one")
    void rejectsStartExactlyNow() {
        assertThatThrownBy(() -> handler.resolveSlots(request(NOW, Duration.ofHours(2), null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("use an INSTANT booking");
    }

    @Test
    @DisplayName("a recurrence rule belongs to a recurring booking")
    void rejectsRecurrence() {
        RecurrenceRule rule = new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY), LocalTime.of(9, 0),
                Duration.ofHours(2), MONDAY, MONDAY.plusDays(6));

        assertThatThrownBy(() -> handler.resolveSlots(
                request(TUESDAY.atTime(14, 0), Duration.ofHours(2), rule)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("must not carry a recurrence");
    }
}
