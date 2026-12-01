package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import com.rupeek.maid.service.payment.PaymentGateway;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Mock card provider. A real adapter would call the PSP here; the rest of the system cannot
 * tell the difference because it only sees {@link PaymentGateway}.
 */
@Component
public class CardPaymentGateway implements PaymentGateway {

    private static final Money PER_TRANSACTION_LIMIT = Money.of(50_000);

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CARD;
    }

    @Override
    public GatewayResponse charge(ChargeRequest request) {
        if (request.amount().isGreaterThan(PER_TRANSACTION_LIMIT)) {
            return GatewayResponse.failure("amount exceeds per-transaction card limit of " + PER_TRANSACTION_LIMIT);
        }
        return GatewayResponse.success("card_" + UUID.randomUUID().toString().substring(0, 10));
    }

    @Override
    public GatewayResponse refund(String gatewayReference, Money amount) {
        return GatewayResponse.success("card_rfnd_" + gatewayReference);
    }
}
