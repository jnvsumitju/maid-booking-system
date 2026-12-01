package com.rupeek.maid.domain.payment;

/**
 * Supported tender types. A new method means a new {@code PaymentGateway} bean plus a
 * constant here — no changes to {@code PaymentService} or any caller.
 */
public enum PaymentMethod {
    CARD, UPI, WALLET
}
