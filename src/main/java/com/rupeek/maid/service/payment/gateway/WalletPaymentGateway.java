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
 */
@Component
public class WalletPaymentGateway implements PaymentGateway {

    private final Map<String, Money> balances = new ConcurrentHashMap<>();

    @Override
    public PaymentMethod method() {
        return PaymentMethod.WALLET;
    }

    public void credit(String customerId, Money amount) {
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
        return GatewayResponse.success("wlt_" + UUID.randomUUID().toString().substring(0, 10));
    }

    @Override
    public GatewayResponse refund(String gatewayReference, Money amount) {
        return GatewayResponse.success("wlt_rfnd_" + gatewayReference);
    }
}
