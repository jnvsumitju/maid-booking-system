package com.rupeek.maid.service.payment;

import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.payment.PaymentMethod;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class PaymentGatewayRegistry {

    private final Map<PaymentMethod, PaymentGateway> gateways = new EnumMap<>(PaymentMethod.class);

    public PaymentGatewayRegistry(List<PaymentGateway> gateways) {
        for (PaymentGateway gateway : gateways) {
            PaymentGateway existing = this.gateways.putIfAbsent(gateway.method(), gateway);
            if (existing != null) {
                throw new IllegalStateException("Two gateways registered for " + gateway.method());
            }
        }
    }

    public PaymentGateway gatewayFor(PaymentMethod method) {
        PaymentGateway gateway = gateways.get(method);
        if (gateway == null) {
            throw new InvalidRequestException("Unsupported payment method: " + method);
        }
        return gateway;
    }
}
