package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import com.rupeek.maid.service.payment.PaymentGateway;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mock in-house wallet. Holds a balance so the "payment declined" path is exercisable, and
 * refunds credit back to the wallet.
 *
 * <p>{@link PaymentGateway#refund} is only given the gateway reference, so each charge remembers
 * whose wallet it came out of — that mapping is how a refund finds the customer to credit.
 */
@Component
public class WalletPaymentGateway implements PaymentGateway {

    private final Map<String, Money> balances = new ConcurrentHashMap<>();
    private final Map<String, String> customerByChargeReference = new ConcurrentHashMap<>();

    @Override
    public PaymentMethod method() {
        return PaymentMethod.WALLET;
    }

    public synchronized void credit(String customerId, Money amount) {
        balances.merge(customerId, amount, Money::plus);
    }

    public Money balanceOf(String customerId) {
        return balances.getOrDefault(customerId, Money.ZERO);
    }

    @Override
    public synchronized GatewayResponse charge(ChargeRequest request) {
        Money balance = balanceOf(request.customerId());
        if (request.amount().isGreaterThan(balance)) {
            return GatewayResponse.failure("insufficient wallet balance: have " + balance
                    + ", need " + request.amount());
        }
        balances.put(request.customerId(), balance.minus(request.amount()));

        String reference = "wlt_" + UUID.randomUUID().toString().substring(0, 10);
        customerByChargeReference.put(reference, request.customerId());
        return GatewayResponse.success(reference);
    }

    @Override
    public synchronized GatewayResponse refund(String gatewayReference, Money amount) {
        String customerId = customerByChargeReference.get(gatewayReference);
        if (customerId == null) {
            return GatewayResponse.failure("unknown wallet charge: " + gatewayReference);
        }
        credit(customerId, amount);
        return GatewayResponse.success("wlt_rfnd_" + gatewayReference);
    }
}
