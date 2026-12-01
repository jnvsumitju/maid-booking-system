package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Maid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

/**
 * Dynamic pricing as a decorator: adds a surcharge for morning/evening rush slots and
 * delegates the base amount. Swapping or stacking pricing rules needs no change to
 * {@code BookingService}, which only knows {@link PricingStrategy}.
 */
@Primary
@Component
public class PeakHourSurchargePricing implements PricingStrategy {

    private static final LocalTime MORNING_PEAK_FROM = LocalTime.of(7, 0);
    private static final LocalTime MORNING_PEAK_TO = LocalTime.of(10, 0);
    private static final LocalTime EVENING_PEAK_FROM = LocalTime.of(18, 0);
    private static final LocalTime EVENING_PEAK_TO = LocalTime.of(21, 0);

    private final PricingStrategy delegate;
    private final int surchargePercent;

    public PeakHourSurchargePricing(@Qualifier("hourlyRatePricing") PricingStrategy delegate,
                                    @Value("${maid-booking.pricing.peak-surcharge-percent:25}") int surchargePercent) {
        this.delegate = delegate;
        this.surchargePercent = surchargePercent;
    }

    @Override
    public Money priceFor(Maid maid, TimeSlot slot) {
        Money base = delegate.priceFor(maid, slot);
        return isPeak(slot.start().toLocalTime()) ? base.plus(base.percentage(surchargePercent)) : base;
    }

    private boolean isPeak(LocalTime start) {
        return within(start, MORNING_PEAK_FROM, MORNING_PEAK_TO) || within(start, EVENING_PEAK_FROM, EVENING_PEAK_TO);
    }

    private boolean within(LocalTime time, LocalTime from, LocalTime to) {
        return !time.isBefore(from) && time.isBefore(to);
    }
}
