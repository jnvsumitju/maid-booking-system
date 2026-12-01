package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;

import static com.rupeek.maid.testsupport.MaidBuilder.MONDAY_NINE_TO_SIX;
import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

/** The default fixture maid works Mondays 09:00-18:00. */
class AvailabilityFilterTest {

    private final AvailabilityFilter filter = new AvailabilityFilter();

    private boolean matches(Maid maid, TimeSlot slot) {
        return filter.matches(maid, SearchCriteria.builder().slot(slot).build());
    }

    @Test
    @DisplayName("passes every maid when the search names no slot")
    void absentCriterionMatchesEveryone() {
        Maid maid = aMaid().alreadyBooked(onMonday(10, 12)).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Nested
    @DisplayName("working hours")
    class WorkingHours {

        @Test
        @DisplayName("keeps a maid when the slot sits inside her window")
        void keepsSlotInsideWindow() {
            assertThat(matches(aMaid().build(), onMonday(10, 12))).isTrue();
        }

        @Test
        @DisplayName("window bounds are inclusive: the full 09:00-18:00 shift matches")
        void keepsSlotSpanningTheWholeWindow() {
            assertThat(matches(aMaid().build(), onMonday(9, 18))).isTrue();
        }

        @Test
        @DisplayName("drops a slot starting before the window opens")
        void dropsSlotStartingTooEarly() {
            assertThat(matches(aMaid().build(), onMonday(8, 10))).isFalse();
        }

        @Test
        @DisplayName("drops a slot ending after the window closes")
        void dropsSlotEndingTooLate() {
            assertThat(matches(aMaid().build(), onMonday(17, 19))).isFalse();
        }

        @Test
        @DisplayName("drops a slot on a day she does not work")
        void dropsSlotOnAnotherDay() {
            assertThat(matches(aMaid().build(), on(TUESDAY, 10, 12))).isFalse();
        }

        @Test
        @DisplayName("any one of several windows is enough")
        void keepsSlotCoveredByASecondWindow() {
            Maid maid = aMaid()
                    .working(MONDAY_NINE_TO_SIX,
                            new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(14, 0), LocalTime.of(20, 0)))
                    .build();

            assertThat(matches(maid, on(TUESDAY, 15, 17))).isTrue();
            assertThat(matches(maid, on(TUESDAY, 10, 12))).isFalse();
        }
    }

    @Nested
    @DisplayName("already booked work")
    class AlreadyBooked {

        @Test
        @DisplayName("drops a maid whose booking overlaps the requested slot")
        void dropsOverlappingSlot() {
            Maid maid = aMaid().alreadyBooked(onMonday(10, 12)).build();

            assertThat(matches(maid, onMonday(11, 13))).isFalse();
        }

        @Test
        @DisplayName("drops a maid already booked for exactly that slot")
        void dropsIdenticalSlot() {
            Maid maid = aMaid().alreadyBooked(onMonday(10, 12)).build();

            assertThat(matches(maid, onMonday(10, 12))).isFalse();
        }

        @Test
        @DisplayName("slots are half-open: a booking ending at 12:00 leaves 12:00-14:00 free")
        void keepsBackToBackSlot() {
            Maid maid = aMaid().alreadyBooked(onMonday(10, 12)).build();

            assertThat(matches(maid, onMonday(12, 14))).isTrue();
        }

        @Test
        @DisplayName("a booking on one day does not block the same hours on another")
        void keepsSameHoursOnAnotherDay() {
            Maid maid = aMaid()
                    .working(MONDAY_NINE_TO_SIX,
                            new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                    .alreadyBooked(onMonday(10, 12))
                    .build();

            assertThat(matches(maid, on(TUESDAY, 10, 12))).isTrue();
        }
    }
}
