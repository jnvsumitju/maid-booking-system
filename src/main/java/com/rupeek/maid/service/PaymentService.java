package com.rupeek.maid.service;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.PaymentFailedException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.payment.Payment;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.PaymentRepository;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import com.rupeek.maid.service.payment.PaymentGatewayRegistry;
import com.rupeek.maid.utils.IdGenerator;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * Takes money for one occurrence at a time. Recurring bookings are therefore charged per
 * visit: the first payment confirms the booking, later visits are paid as they come up (the
 * natural hook for an auto-debit mandate or a scheduled job).
 *
 * <p>Idempotency: a caller-supplied key is stored with the payment, so a retried request
 * returns the original payment instead of charging twice.
 */
@Service
public class PaymentService {

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGatewayRegistry gateways;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public PaymentService(BookingRepository bookingRepository,
                          PaymentRepository paymentRepository,
                          PaymentGatewayRegistry gateways,
                          IdGenerator idGenerator,
                          Clock clock) {
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.gateways = gateways;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /**
     * Pays for one occurrence. {@code sequence} may be null, meaning "the next unpaid visit".
     *
     * @throws PaymentFailedException when the gateway declines
     */
    public Payment pay(String bookingId, Integer sequence, PaymentMethod method, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidRequestException("idempotencyKey is required for payments");
        }
        Payment existing = paymentRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            if (!existing.isSuccessful()) {
                throw new PaymentFailedException(existing.failureReason());
            }
            return existing;
        }

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
        BookingOccurrence occurrence = sequence == null
                ? booking.nextUnpaidOccurrence()
                        .orElseThrow(() -> new InvalidRequestException("Booking " + bookingId + " has nothing left to pay for"))
                : booking.occurrence(sequence);

        ChargeRequest chargeRequest = new ChargeRequest(
                bookingId + "#" + occurrence.sequence(), booking.customerId(), occurrence.price());
        GatewayResponse response = gateways.gatewayFor(method).charge(chargeRequest);

        if (!response.success()) {
            paymentRepository.save(Payment.failed(idGenerator.newId("pay"), bookingId, occurrence.sequence(),
                    occurrence.price(), method, idempotencyKey, response.failureReason(), clock.instant()));
            throw new PaymentFailedException(response.failureReason());
        }

        Payment payment = Payment.successful(idGenerator.newId("pay"), bookingId, occurrence.sequence(),
                occurrence.price(), method, idempotencyKey, response.gatewayReference(), clock.instant());
        // The booking owns the state change; the payment record is just evidence.
        booking.recordPayment(occurrence.sequence(), payment.id());
        paymentRepository.save(payment);
        bookingRepository.save(booking);
        return payment;
    }

    /** Refunds (fully or partly) the payment that settled an occurrence. */
    public Money refundForOccurrence(String bookingId, BookingOccurrence occurrence, Money amount) {
        if (amount.isZero()) {
            return Money.ZERO;
        }
        // paymentId is null for an occurrence that was never paid for: report that as a
        // not-found rather than letting the repository lookup blow up on a null key.
        Payment payment = Optional.ofNullable(occurrence.paymentId())
                .flatMap(paymentRepository::findById)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", String.valueOf(occurrence.paymentId())));
        GatewayResponse response = gateways.gatewayFor(payment.method())
                .refund(payment.gatewayReference(), amount);
        if (!response.success()) {
            throw new PaymentFailedException("refund declined: " + response.failureReason());
        }
        payment.recordRefund(amount);
        paymentRepository.save(payment);
        return amount;
    }

    public List<Payment> paymentsOf(String bookingId) {
        return paymentRepository.findByBookingId(bookingId);
    }
}
