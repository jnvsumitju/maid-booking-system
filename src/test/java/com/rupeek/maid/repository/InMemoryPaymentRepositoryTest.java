package com.rupeek.maid.repository;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.Payment;
import com.rupeek.maid.domain.payment.PaymentMethod;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryPaymentRepositoryTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    private final PaymentRepository repository = new InMemoryPaymentRepository();

    private Payment payment(String id, String bookingId, String idempotencyKey) {
        return Payment.successful(id, bookingId, 1, Money.of(400), PaymentMethod.CARD,
                idempotencyKey, "card_" + id, AT);
    }

    @Test
    @DisplayName("a saved payment is returned and can be found by id")
    void savesAndFindsById() {
        Payment payment = payment("pay-1", "bkg-1", "key-1");

        assertThat(repository.save(payment)).isSameAs(payment);
        assertThat(repository.findById("pay-1")).contains(payment);
    }

    @Test
    @DisplayName("the idempotency key finds the payment it was charged with")
    void findsByIdempotencyKey() {
        Payment payment = repository.save(payment("pay-1", "bkg-1", "key-1"));

        assertThat(repository.findByIdempotencyKey("key-1")).contains(payment);
    }

    @Test
    @DisplayName("a key that was never used is empty, which is what lets a new charge through")
    void unknownIdempotencyKeyIsEmpty() {
        repository.save(payment("pay-1", "bkg-1", "key-1"));

        assertThat(repository.findByIdempotencyKey("key-2")).isEmpty();
    }

    @Test
    @DisplayName("each key maps to its own payment")
    void keysAreIndependent() {
        repository.save(payment("pay-1", "bkg-1", "key-1"));
        repository.save(payment("pay-2", "bkg-1", "key-2"));

        assertThat(repository.findByIdempotencyKey("key-1")).map(Payment::id).contains("pay-1");
        assertThat(repository.findByIdempotencyKey("key-2")).map(Payment::id).contains("pay-2");
    }

    @Test
    @DisplayName("re-saving a payment after a refund keeps one entry and both lookups working")
    void saveIsAnUpsert() {
        Payment payment = repository.save(payment("pay-1", "bkg-1", "key-1"));

        payment.recordRefund(Money.of(400));
        repository.save(payment);

        assertThat(repository.findByBookingId("bkg-1")).hasSize(1);
        assertThat(repository.findById("pay-1")).map(Payment::refundedAmount).contains(Money.of(400));
        assertThat(repository.findByIdempotencyKey("key-1")).map(Payment::refundedAmount)
                .contains(Money.of(400));
    }

    @Test
    @DisplayName("payments are listed per booking")
    void findsByBooking() {
        repository.save(payment("pay-1", "bkg-1", "key-1"));
        repository.save(payment("pay-2", "bkg-1", "key-2"));
        repository.save(payment("pay-3", "bkg-2", "key-3"));

        assertThat(repository.findByBookingId("bkg-1")).extracting(Payment::id)
                .containsExactlyInAnyOrder("pay-1", "pay-2");
        assertThat(repository.findByBookingId("bkg-2")).extracting(Payment::id).containsExactly("pay-3");
        assertThat(repository.findByBookingId("bkg-9")).isEmpty();
    }

    @Test
    @DisplayName("an unknown payment id is empty, not null")
    void unknownIdIsEmpty() {
        assertThat(repository.findById("ghost")).isEmpty();
    }

    @Test
    @DisplayName("a null id is rejected outright, which is why PaymentService checks before looking up")
    void nullIdIsNotTolerated() {
        // ConcurrentHashMap does not accept null keys; callers must not reach here with one.
        assertThatThrownBy(() -> repository.findById(null))
                .isInstanceOf(NullPointerException.class);
    }
}
