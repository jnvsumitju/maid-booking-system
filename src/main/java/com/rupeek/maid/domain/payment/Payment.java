package com.rupeek.maid.domain.payment;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;

import java.time.Instant;
import java.util.Objects;

/**
 * A charge against a single booking occurrence. Recurring bookings therefore produce one
 * payment per visit, which is what makes per-occurrence refunds straightforward.
 */
public class Payment {

    private final String id;
    private final String bookingId;
    private final int occurrenceSequence;
    private final Money amount;
    private final PaymentMethod method;
    private final String idempotencyKey;
    private final String gatewayReference;
    private final Instant createdAt;
    private PaymentStatus status;
    private String failureReason;
    private Money refundedAmount = Money.ZERO;

    private Payment(String id, String bookingId, int occurrenceSequence, Money amount, PaymentMethod method,
                    String idempotencyKey, String gatewayReference, PaymentStatus status, String failureReason,
                    Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.bookingId = Objects.requireNonNull(bookingId);
        this.occurrenceSequence = occurrenceSequence;
        this.amount = Objects.requireNonNull(amount);
        this.method = Objects.requireNonNull(method);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.gatewayReference = gatewayReference;
        this.status = status;
        this.failureReason = failureReason;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public static Payment successful(String id, String bookingId, int sequence, Money amount, PaymentMethod method,
                                     String idempotencyKey, String gatewayReference, Instant at) {
        return new Payment(id, bookingId, sequence, amount, method, idempotencyKey, gatewayReference,
                PaymentStatus.SUCCESS, null, at);
    }

    public static Payment failed(String id, String bookingId, int sequence, Money amount, PaymentMethod method,
                                 String idempotencyKey, String reason, Instant at) {
        return new Payment(id, bookingId, sequence, amount, method, idempotencyKey, null,
                PaymentStatus.FAILED, reason, at);
    }

    public void recordRefund(Money refund) {
        if (status != PaymentStatus.SUCCESS && status != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new InvalidStateTransitionException("Payment " + id, status, PaymentStatus.REFUNDED);
        }
        Money total = refundedAmount.plus(refund);
        if (total.isGreaterThan(amount)) {
            throw new InvalidStateTransitionException(
                    "refund of " + refund + " exceeds captured amount " + amount + " on payment " + id);
        }
        this.refundedAmount = total;
        this.status = total.equals(amount) ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
    }

    public boolean isSuccessful() {
        return status != PaymentStatus.FAILED;
    }

    public String id() {
        return id;
    }

    public String bookingId() {
        return bookingId;
    }

    public int occurrenceSequence() {
        return occurrenceSequence;
    }

    public Money amount() {
        return amount;
    }

    public PaymentMethod method() {
        return method;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String gatewayReference() {
        return gatewayReference;
    }

    public PaymentStatus status() {
        return status;
    }

    public String failureReason() {
        return failureReason;
    }

    public Money refundedAmount() {
        return refundedAmount;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
