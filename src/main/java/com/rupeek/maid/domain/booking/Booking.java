package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.ServiceType;

import java.time.Instant;
import java.util.*;

/**
 * Booking aggregate. Owns its occurrences and its own state machine: callers ask the booking
 * to change, they never set a status.
 */
public class Booking {

    private final String id;
    private final String customerId;
    private final String maidId;
    private final ServiceType serviceType;
    private final BookingType type;
    private final RecurrenceRule recurrence;
    private final List<BookingOccurrence> occurrences;
    private final Instant createdAt;
    private BookingStatus status = BookingStatus.PENDING_PAYMENT;

    public Booking(String id,
                   String customerId,
                   String maidId,
                   ServiceType serviceType,
                   BookingType type,
                   RecurrenceRule recurrence,
                   List<BookingOccurrence> occurrences,
                   Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.maidId = Objects.requireNonNull(maidId, "maidId");
        this.serviceType = Objects.requireNonNull(serviceType, "serviceType");
        this.type = Objects.requireNonNull(type, "type");
        this.recurrence = recurrence;
        if (occurrences == null || occurrences.isEmpty()) {
            throw new InvalidRequestException("a booking needs at least one occurrence");
        }
        this.occurrences = new ArrayList<>(occurrences);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public BookingOccurrence occurrence(int sequence) {
        return occurrences.stream()
                .filter(o -> o.sequence() == sequence)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Occurrence of booking " + id, String.valueOf(sequence)));
    }

    /**
     * The next occurrence still awaiting payment — what "pay for this booking" means by default.
     */
    public Optional<BookingOccurrence> nextUnpaidOccurrence() {
        return occurrences.stream()
                .filter(o -> o.status() == OccurrenceStatus.PENDING_PAYMENT)
                .findFirst();
    }

    public List<BookingOccurrence> activeOccurrences() {
        return occurrences.stream().filter(o -> o.status().isActive()).toList();
    }

    public List<TimeSlot> slots() {
        return occurrences.stream().map(BookingOccurrence::slot).toList();
    }

    public Money totalPrice() {
        return occurrences.stream().map(BookingOccurrence::price).reduce(Money.ZERO, Money::plus);
    }

    /** Called once the first occurrence is paid for. */
    public void confirm() {
        transitionTo(BookingStatus.CONFIRMED);
    }

    /**
     * Records that an occurrence has been paid. A booking becomes CONFIRMED on its first
     * successful payment; later occurrences of a recurring booking are paid per visit.
     */
    public void recordPayment(int sequence, String paymentId) {
        requireNotTerminal();
        occurrence(sequence).markPaid(paymentId);
        if (status == BookingStatus.PENDING_PAYMENT) {
            confirm();
        }
    }

    /**
     * Cancels one occurrence. When nothing active is left the whole booking is cancelled.
     * @return the occurrence that was cancelled
     */
    public BookingOccurrence cancelOccurrence(int sequence, Money refund) {
        requireNotTerminal();
        BookingOccurrence occurrence = occurrence(sequence);
        occurrence.cancel(refund);
        settleIfNothingActiveLeft();
        return occurrence;
    }

    /** Marks a visit as served. */
    public BookingOccurrence completeOccurrence(int sequence) {
        requireNotTerminal();
        BookingOccurrence occurrence = occurrence(sequence);
        occurrence.markCompleted();
        settleIfNothingActiveLeft();
        return occurrence;
    }

    /**
     * A booking is only as alive as its occurrences: once none are active it settles into
     * COMPLETED if any visit was served, otherwise CANCELLED.
     */
    private void settleIfNothingActiveLeft() {
        if (!activeOccurrences().isEmpty()) {
            return;
        }
        boolean anyServed = occurrences.stream().anyMatch(o -> o.status() == OccurrenceStatus.COMPLETED);
        this.status = anyServed ? BookingStatus.COMPLETED : BookingStatus.CANCELLED;
    }

    private void requireNotTerminal() {
        if (status.isTerminal()) {
            throw new InvalidStateTransitionException("Booking " + id + " is already " + status);
        }
    }

    private void transitionTo(BookingStatus next) {
        if (!status.canTransitionTo(next)) {
            throw new InvalidStateTransitionException("Booking " + id, status, next);
        }
        this.status = next;
    }

    public String id() {
        return id;
    }

    public String customerId() {
        return customerId;
    }

    public String maidId() {
        return maidId;
    }

    public ServiceType serviceType() {
        return serviceType;
    }

    public BookingType type() {
        return type;
    }

    public Optional<RecurrenceRule> recurrence() {
        return Optional.ofNullable(recurrence);
    }

    public List<BookingOccurrence> occurrences() {
        return Collections.unmodifiableList(occurrences);
    }

    public BookingStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
