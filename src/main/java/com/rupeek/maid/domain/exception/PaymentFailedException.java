package com.rupeek.maid.domain.exception;

public class PaymentFailedException extends DomainException {
    public PaymentFailedException(String reason) {
        super("Payment failed: " + reason);
    }
}
