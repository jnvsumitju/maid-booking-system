package com.rupeek.maid.service.strategy;

import com.rupeek.maid.domain.Money;

import java.time.Duration;

/**
 * How much of a paid visit comes back when it is cancelled. Pluggable on purpose: a
 * promotional, subscription or city-specific policy is a different bean, not an edit here.
 */
public interface RefundPolicy {

    /**
     * @param amountPaid    what was captured for the visit
     * @param notice        time between cancellation and the start of the visit; negative once
     *                      the visit has already started
     */
    Money refundFor(Money amountPaid, Duration notice);
}
