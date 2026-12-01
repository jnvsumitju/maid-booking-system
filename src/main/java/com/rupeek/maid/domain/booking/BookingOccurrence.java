package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;

import java.util.Objects;

/**
 * One visit. A single (instant/scheduled) booking has exactly one occurrence, a recurring
 * booking has many — which is what lets payment, cancellation and refunds be written once.
 */
public class BookingOccurrence {

    private final int sequence;
    private final TimeSlot slot;
    private final Money price;
    private OccurrenceStatus status = OccurrenceStatus.PENDING_PAYMENT;
    private String paymentId;
    private Money refundedAmount = Money.ZERO;

    public BookingOccurrence(int sequence, TimeSlot slot, Money price) {
        if (sequence < 1) {
            throw new IllegalArgumentException("sequence is 1-based: " + sequence);
        }
        this.sequence = sequence;
        this.slot = Objects.requireNonNull(slot, "slot");
        this.price = Objects.requireNonNull(price, "price");
    }

    public void markPaid(String paymentId) {
        transitionTo(OccurrenceStatus.PAID);
        this.paymentId = Objects.requireNonNull(paymentId, "paymentId");
    }

    public void markCompleted() {
        transitionTo(OccurrenceStatus.COMPLETED);
    }

    public void cancel(Money refund) {
        transitionTo(OccurrenceStatus.CANCELLED);
        this.refundedAmount = Objects.requireNonNull(refund, "refund");
    }

    private void transitionTo(OccurrenceStatus next) {
        if (!status.canTransitionTo(next)) {
            throw new InvalidStateTransitionException("Occurrence #" + sequence, status, next);
        }
        this.status = next;
    }

    public boolean isPaid() {
        return status == OccurrenceStatus.PAID;
    }

    public int sequence() {
        return sequence;
    }

    public TimeSlot slot() {
        return slot;
    }

    public Money price() {
        return price;
    }

    public OccurrenceStatus status() {
        return status;
    }

    public String paymentId() {
        return paymentId;
    }

    public Money refundedAmount() {
        return refundedAmount;
    }
}
