package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Maid;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Baseline: the maid's hourly rate pro-rated over the slot length. */
@Component("hourlyRatePricing")
public class HourlyRatePricing implements PricingStrategy {

    @Override
    public Money priceFor(Maid maid, TimeSlot slot) {
        BigDecimal hours = BigDecimal.valueOf(slot.duration().toMinutes())
                .divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
        return maid.hourlyRate().multipliedBy(hours);
    }
}
