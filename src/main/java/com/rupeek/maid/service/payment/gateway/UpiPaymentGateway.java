package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import com.rupeek.maid.service.payment.PaymentGateway;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Mock UPI provider. */
@Component
public class UpiPaymentGateway implements PaymentGateway {

    @Override
    public PaymentMethod method() {
        return PaymentMethod.UPI;
    }

    @Override
    public GatewayResponse charge(ChargeRequest request) {
        return GatewayResponse.success("upi_" + UUID.randomUUID().toString().substring(0, 10));
    }

    @Override
    public GatewayResponse refund(String gatewayReference, Money amount) {
        return GatewayResponse.success("upi_rfnd_" + gatewayReference);
    }
}
