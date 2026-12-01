package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Maid;

/**
 * How one visit is priced. Implementations are composable: {@link PeakHourSurchargePricing}
 * decorates another strategy rather than editing it (open for extension, closed for
 * modification).
 */
public interface PricingStrategy {

    Money priceFor(Maid maid, TimeSlot slot);
}
