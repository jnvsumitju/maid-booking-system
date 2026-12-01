package com.rupeek.maid.service.payment;

import com.rupeek.maid.domain.Money;

/** What our side tells a gateway. Deliberately free of any gateway-specific field. */
public record ChargeRequest(String referenceId, String customerId, Money amount) {
}
