package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Default policy: the more notice we get, the more comes back.
 * 24h+ → full refund, 4h+ → half, less → nothing.
 */
@Component
public class TieredNoticeRefundPolicy implements RefundPolicy {

    private final Duration fullRefundNotice;
    private final Duration halfRefundNotice;

    public TieredNoticeRefundPolicy(
            @Value("${maid-booking.refund.full-refund-notice-hours:24}") long fullRefundNoticeHours,
            @Value("${maid-booking.refund.half-refund-notice-hours:4}") long halfRefundNoticeHours) {
        this.fullRefundNotice = Duration.ofHours(fullRefundNoticeHours);
        this.halfRefundNotice = Duration.ofHours(halfRefundNoticeHours);
    }

    @Override
    public Money refundFor(Money amountPaid, Duration notice) {
        if (notice.compareTo(fullRefundNotice) >= 0) {
            return amountPaid;
        }
        if (notice.compareTo(halfRefundNotice) >= 0) {
            return amountPaid.percentage(50);
        }
        return Money.ZERO;
    }
}
