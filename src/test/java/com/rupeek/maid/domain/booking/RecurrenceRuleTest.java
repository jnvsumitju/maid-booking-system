package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecurrenceRuleTest {

    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final Duration TWO_HOURS = Duration.ofHours(2);

    private RecurrenceRule rule(Set<DayOfWeek> days, LocalDate from, LocalDate until) {
        return new RecurrenceRule(days, NINE, TWO_HOURS, from, until);
    }

    @Test
    @DisplayName("expands to one slot per matching day, start and end dates included")
    void expandsMatchingDays() {
        // Monday 7 Dec 2026 to Sunday 13 Dec 2026
        RecurrenceRule rule = rule(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), MONDAY, MONDAY.plusDays(6));

        assertThat(rule.expand()).containsExactly(
                new TimeSlot(MONDAY.atTime(9, 0), MONDAY.atTime(11, 0)),
                new TimeSlot(MONDAY.plusDays(2).atTime(9, 0), MONDAY.plusDays(2).atTime(11, 0)));
    }

    @Test
    @DisplayName("a single-day range that matches yields exactly one slot")
    void expandsSingleDayRange() {
        RecurrenceRule rule = rule(EnumSet.of(DayOfWeek.MONDAY), MONDAY, MONDAY);

        assertThat(rule.expand()).containsExactly(new TimeSlot(MONDAY.atTime(9, 0), MONDAY.atTime(11, 0)));
    }

    @Test
    @DisplayName("every slot carries the rule's duration")
    void slotsCarryTheDuration() {
        RecurrenceRule rule = new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY), NINE, Duration.ofMinutes(90),
                MONDAY, MONDAY.plusDays(7));

        assertThat(rule.expand()).allSatisfy(slot ->
                assertThat(slot.duration()).isEqualTo(Duration.ofMinutes(90)));
    }

    @Test
    @DisplayName("a range that contains none of the chosen days is rejected")
    void rejectsRangeWithoutAMatchingDay() {
        // Tuesday to Thursday can never contain a Sunday
        RecurrenceRule rule = rule(EnumSet.of(DayOfWeek.SUNDAY), MONDAY.plusDays(1), MONDAY.plusDays(3));

        assertThatThrownBy(rule::expand)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("matches no date");
    }

    @Test
    @DisplayName("the days of week are copied, so later edits to the caller's set do not leak in")
    void copiesDays() {
        Set<DayOfWeek> days = new HashSet<>(Set.of(DayOfWeek.MONDAY));
        RecurrenceRule rule = rule(days, MONDAY, MONDAY.plusDays(6));

        days.add(DayOfWeek.TUESDAY);

        assertThat(rule.days()).containsExactly(DayOfWeek.MONDAY);
        assertThat(rule.expand()).hasSize(1);
    }

    @Test
    @DisplayName("expansion is capped so a careless range cannot hold unbounded inventory")
    void capsExpansion() {
        Set<DayOfWeek> everyDay = EnumSet.allOf(DayOfWeek.class);

        RecurrenceRule atTheCap = rule(everyDay, MONDAY, MONDAY.plusDays(RecurrenceRule.MAX_OCCURRENCES - 1));
        assertThat(atTheCap.expand()).hasSize(RecurrenceRule.MAX_OCCURRENCES);

        RecurrenceRule overTheCap = rule(everyDay, MONDAY, MONDAY.plusDays(RecurrenceRule.MAX_OCCURRENCES));
        assertThatThrownBy(overTheCap::expand)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("exceed " + RecurrenceRule.MAX_OCCURRENCES);
    }

    @Test
    @DisplayName("a rule needs at least one day of week")
    void rejectsNoDays() {
        assertThatThrownBy(() -> rule(Set.of(), MONDAY, MONDAY.plusDays(6)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("at least one day");

        assertThatThrownBy(() -> rule(null, MONDAY, MONDAY.plusDays(6)))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("a visit must last some time")
    void rejectsNonPositiveDuration() {
        assertThatThrownBy(() -> new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY), NINE, Duration.ZERO,
                MONDAY, MONDAY.plusDays(6)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("duration must be positive");

        assertThatThrownBy(() -> new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY), NINE, Duration.ofHours(-1),
                MONDAY, MONDAY.plusDays(6)))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("the range must not run backwards")
    void rejectsInvertedRange() {
        assertThatThrownBy(() -> rule(EnumSet.of(DayOfWeek.MONDAY), MONDAY, MONDAY.minusDays(1)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("must not precede");
    }
}
