package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.Maid;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The surcharge decorates a base strategy, so these tests pin down both the peak windows and
 * the fact that the base amount still comes from the delegate.
 */
class PeakHourSurchargePricingTest {

    private final Maid maid = aMaid().withHourlyRate(200).build();

    private PricingStrategy pricing(int surchargePercent) {
        return new PeakHourSurchargePricing(new HourlyRatePricing(), surchargePercent);
    }

    @ParameterizedTest(name = "a visit starting at {0}:00 is peak")
    @CsvSource({"7", "8", "9", "18", "19", "20"})
    @DisplayName("morning and evening rush slots carry the surcharge")
    void chargesPeakHours(int startHour) {
        Money price = pricing(25).priceFor(maid, onMonday(startHour, startHour + 1));

        assertThat(price).isEqualTo(Money.of(250));
    }

    @ParameterizedTest(name = "a visit starting at {0}:00 is off-peak")
    @CsvSource({"6", "10", "11", "14", "17", "21", "22"})
    @DisplayName("off-peak slots are charged at the base rate")
    void leavesOffPeakHoursAlone(int startHour) {
        Money price = pricing(25).priceFor(maid, onMonday(startHour, startHour + 1));

        assertThat(price).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("the peak window is half-open: 07:00 is in, 10:00 is already out")
    void peakWindowBoundaries() {
        assertThat(pricing(25).priceFor(maid, onMonday(7, 8))).isEqualTo(Money.of(250));
        assertThat(pricing(25).priceFor(maid, onMonday(10, 11))).isEqualTo(Money.of(200));
        assertThat(pricing(25).priceFor(maid, onMonday(18, 19))).isEqualTo(Money.of(250));
        assertThat(pricing(25).priceFor(maid, onMonday(21, 22))).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("only the start of the visit decides whether it is peak")
    void onlyTheStartMatters() {
        // 09:00-12:00 starts in the morning peak, so the whole visit is surcharged
        assertThat(pricing(25).priceFor(maid, onMonday(9, 12))).isEqualTo(Money.of(750));
        // 17:00-20:00 runs into the evening peak but starts outside it
        assertThat(pricing(25).priceFor(maid, onMonday(17, 20))).isEqualTo(Money.of(600));
    }

    @Test
    @DisplayName("the surcharge percentage is configurable")
    void surchargeIsConfigurable() {
        assertThat(pricing(0).priceFor(maid, onMonday(9, 10))).isEqualTo(Money.of(200));
        assertThat(pricing(50).priceFor(maid, onMonday(9, 10))).isEqualTo(Money.of(300));
        assertThat(pricing(100).priceFor(maid, onMonday(9, 10))).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("the base amount comes from the delegate, not from the maid's rate directly")
    void delegatesTheBaseAmount() {
        PricingStrategy flatFifty = (m, slot) -> Money.of(50);

        PricingStrategy pricing = new PeakHourSurchargePricing(flatFifty, 25);

        assertThat(pricing.priceFor(maid, onMonday(9, 12))).isEqualTo(Money.of("62.50"));
        assertThat(pricing.priceFor(maid, onMonday(12, 15))).isEqualTo(Money.of(50));
    }
}
