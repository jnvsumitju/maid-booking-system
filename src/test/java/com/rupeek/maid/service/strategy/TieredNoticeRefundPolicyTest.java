package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Default tiers: 24h+ full, 4h+ half, less than 4h nothing. */
class TieredNoticeRefundPolicyTest {

    private static final Money PAID = Money.of(400);

    private final RefundPolicy policy = new TieredNoticeRefundPolicy(24, 4);

    @Test
    @DisplayName("plenty of notice refunds everything")
    void fullRefundWithPlentyOfNotice() {
        assertThat(policy.refundFor(PAID, Duration.ofDays(3))).isEqualTo(PAID);
    }

    @Test
    @DisplayName("exactly 24 hours' notice still refunds everything")
    void fullRefundAtTheBoundary() {
        assertThat(policy.refundFor(PAID, Duration.ofHours(24))).isEqualTo(PAID);
    }

    @Test
    @DisplayName("a minute under 24 hours drops to half")
    void halfRefundJustUnderTheFullTier() {
        assertThat(policy.refundFor(PAID, Duration.ofHours(24).minusMinutes(1)))
                .isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("exactly 4 hours' notice still refunds half")
    void halfRefundAtTheBoundary() {
        assertThat(policy.refundFor(PAID, Duration.ofHours(4))).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("a minute under 4 hours refunds nothing")
    void noRefundJustUnderTheHalfTier() {
        assertThat(policy.refundFor(PAID, Duration.ofHours(4).minusMinutes(1))).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("cancelling as the visit starts refunds nothing")
    void noRefundWithoutNotice() {
        assertThat(policy.refundFor(PAID, Duration.ZERO)).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("negative notice - the visit has already started - refunds nothing")
    void noRefundOnceTheVisitStarted() {
        assertThat(policy.refundFor(PAID, Duration.ofHours(-2))).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("half of an odd amount keeps paise")
    void halfRefundKeepsPaise() {
        assertThat(policy.refundFor(Money.of(401), Duration.ofHours(5))).isEqualTo(Money.of("200.50"));
    }

    @Test
    @DisplayName("nothing paid means nothing back, whatever the notice")
    void nothingPaidNothingBack() {
        assertThat(policy.refundFor(Money.ZERO, Duration.ofDays(3))).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("the tiers are configurable")
    void tiersAreConfigurable() {
        RefundPolicy generous = new TieredNoticeRefundPolicy(48, 12);

        assertThat(generous.refundFor(PAID, Duration.ofHours(48))).isEqualTo(PAID);
        assertThat(generous.refundFor(PAID, Duration.ofHours(24))).isEqualTo(Money.of(200));
        assertThat(generous.refundFor(PAID, Duration.ofHours(11))).isEqualTo(Money.ZERO);
    }
}
