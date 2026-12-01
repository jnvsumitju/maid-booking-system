package com.rupeek.maid.repository;

import com.rupeek.maid.domain.payment.Payment;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository {

    Payment save(Payment payment);

    Optional<Payment> findById(String id);

    /** Backs payment idempotency: the same key must never charge twice. */
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findByBookingId(String bookingId);
}
