package com.rupeek.maid.service.payment;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;

/**
 * Our abstraction over a third-party provider. Adding a method (net-banking, BNPL, cash on
 * delivery) means adding one bean — {@code PaymentService} and the API layer are untouched.
 */
public interface PaymentGateway {

    PaymentMethod method();

    GatewayResponse charge(ChargeRequest request);

    GatewayResponse refund(String gatewayReference, Money amount);
}
