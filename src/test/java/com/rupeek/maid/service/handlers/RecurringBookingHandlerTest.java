package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.maid.ServiceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecurringBookingHandlerTest {

    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final Duration TWO_HOURS = Duration.ofHours(2);

    private BookingRequestBO request(RecurrenceRule recurrence) {
        return new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING, BookingType.RECURRING,
                null, null, recurrence);
    }

    private RecurrenceRule rule(Set<DayOfWeek> days, int daysOfRange) {
        return new RecurrenceRule(days, NINE, TWO_HOURS, MONDAY, MONDAY.plusDays(daysOfRange));
    }

    private RecurringBookingHandler handlerAt(Clock clock) {
        return new RecurringBookingHandler(clock);
    }

    @Test
    @DisplayName("handles recurring bookings")
    void supportsRecurring() {
        assertThat(handlerAt(clockAt(MONDAY.atTime(8, 0))).supports()).isEqualTo(BookingType.RECURRING);
    }

    @Test
    @DisplayName("expands the rule into one slot per matching day")
    void expandsTheRule() {
        RecurringBookingHandler handler = handlerAt(clockAt(MONDAY.atTime(8, 0)));

        List<TimeSlot> slots = handler.resolveSlots(
                request(rule(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), 6)));

        assertThat(slots).containsExactly(
                new TimeSlot(MONDAY.atTime(9, 0), MONDAY.atTime(11, 0)),
                new TimeSlot(MONDAY.plusDays(2).atTime(9, 0), MONDAY.plusDays(2).atTime(11, 0)));
    }

    @Test
    @DisplayName("visits already behind us are dropped rather than held")
    void dropsPastOccurrences() {
        // midday on the Monday: that morning's 09:00 visit has gone
        RecurringBookingHandler handler = handlerAt(clockAt(MONDAY.atTime(12, 0)));

        List<TimeSlot> slots = handler.resolveSlots(
                request(rule(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), 6)));

        assertThat(slots).containsExactly(
                new TimeSlot(MONDAY.plusDays(2).atTime(9, 0), MONDAY.plusDays(2).atTime(11, 0)));
    }

    @Test
    @DisplayName("a series entirely in the past is rejected")
    void rejectsSeriesFullyInThePast() {
        RecurringBookingHandler handler = handlerAt(clockAt(MONDAY.plusDays(10).atTime(8, 0)));

        assertThatThrownBy(() -> handler.resolveSlots(request(rule(EnumSet.of(DayOfWeek.MONDAY), 6))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("no occurrence left in the future");
    }

    @Test
    @DisplayName("a recurring booking needs a rule")
    void requiresARule() {
        RecurringBookingHandler handler = handlerAt(clockAt(MONDAY.atTime(8, 0)));

        assertThatThrownBy(() -> handler.resolveSlots(request(null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("require a recurrence rule");
    }
}
