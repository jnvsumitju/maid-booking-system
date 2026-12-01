package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Maid;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

class HourlyRatePricingTest {

    private final HourlyRatePricing pricing = new HourlyRatePricing();

    private final Maid maid = aMaid().withHourlyRate(200).build();

    @Test
    @DisplayName("a whole number of hours is the rate times the hours")
    void pricesWholeHours() {
        assertThat(pricing.priceFor(maid, onMonday(10, 12))).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("a one hour visit costs exactly the hourly rate")
    void pricesOneHour() {
        assertThat(pricing.priceFor(maid, onMonday(10, 11))).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("part hours are pro-rated")
    void prorratesPartHours() {
        TimeSlot ninetyMinutes = TimeSlot.of(MONDAY.atTime(10, 0), Duration.ofMinutes(90));
        TimeSlot halfHour = TimeSlot.of(MONDAY.atTime(10, 0), Duration.ofMinutes(30));

        assertThat(pricing.priceFor(maid, ninetyMinutes)).isEqualTo(Money.of(300));
        assertThat(pricing.priceFor(maid, halfHour)).isEqualTo(Money.of(100));
    }

    @Test
    @DisplayName("a duration that does not divide into hours is rounded to paise")
    void roundsAwkwardDurations() {
        TimeSlot fiftyMinutes = TimeSlot.of(MONDAY.atTime(10, 0), Duration.ofMinutes(50));

        // 50/60 h = 0.8333 (4dp) x 200 = 166.6600 -> 166.66
        assertThat(pricing.priceFor(maid, fiftyMinutes)).isEqualTo(Money.of("166.66"));
    }

    @Test
    @DisplayName("the maid's own rate drives the price")
    void usesTheMaidsRate() {
        Maid premium = aMaid().withHourlyRate(350).build();

        assertThat(pricing.priceFor(premium, onMonday(10, 12))).isEqualTo(Money.of(700));
    }
}
