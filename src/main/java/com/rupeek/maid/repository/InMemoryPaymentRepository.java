package com.rupeek.maid.repository;

import com.rupeek.maid.domain.payment.Payment;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryPaymentRepository implements PaymentRepository {

    private final Map<String, Payment> payments = new ConcurrentHashMap<>();
    private final Map<String, String> paymentIdByIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public Payment save(Payment payment) {
        payments.put(payment.id(), payment);
        paymentIdByIdempotencyKey.put(payment.idempotencyKey(), payment.id());
        return payment;
    }

    @Override
    public Optional<Payment> findById(String id) {
        return Optional.ofNullable(payments.get(id));
    }

    @Override
    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return Optional.ofNullable(paymentIdByIdempotencyKey.get(idempotencyKey)).map(payments::get);
    }

    @Override
    public List<Payment> findByBookingId(String bookingId) {
        return payments.values().stream().filter(p -> p.bookingId().equals(bookingId)).toList();
    }
}
