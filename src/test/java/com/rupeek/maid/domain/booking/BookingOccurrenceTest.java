package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingOccurrenceTest {

    private BookingOccurrence occurrence() {
        return new BookingOccurrence(1, onMonday(10, 12), Money.of(400));
    }

    @Test
    @DisplayName("starts pending payment with nothing refunded")
    void startsPendingPayment() {
        BookingOccurrence occurrence = occurrence();

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.PENDING_PAYMENT);
        assertThat(occurrence.isPaid()).isFalse();
        assertThat(occurrence.paymentId()).isNull();
        assertThat(occurrence.refundedAmount()).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("sequence is 1-based")
    void rejectsNonPositiveSequence() {
        assertThatThrownBy(() -> new BookingOccurrence(0, onMonday(10, 12), Money.of(400)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1-based");
    }

    @Test
    @DisplayName("payment records the payment id and flips to PAID")
    void marksPaid() {
        BookingOccurrence occurrence = occurrence();

        occurrence.markPaid("pay-1");

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.PAID);
        assertThat(occurrence.isPaid()).isTrue();
        assertThat(occurrence.paymentId()).isEqualTo("pay-1");
    }

    @Test
    @DisplayName("a visit cannot be served before it is paid for")
    void cannotCompleteBeforePayment() {
        BookingOccurrence occurrence = occurrence();

        assertThatThrownBy(occurrence::markCompleted)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("PENDING_PAYMENT")
                .hasMessageContaining("COMPLETED");

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.PENDING_PAYMENT);
    }

    @Test
    @DisplayName("paid then served is the happy path")
    void paidThenCompleted() {
        BookingOccurrence occurrence = occurrence();

        occurrence.markPaid("pay-1");
        occurrence.markCompleted();

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.COMPLETED);
        assertThat(occurrence.isPaid()).isFalse();
    }

    @Test
    @DisplayName("an unpaid occurrence can be cancelled, with nothing to refund")
    void cancelsBeforePayment() {
        BookingOccurrence occurrence = occurrence();

        occurrence.cancel(Money.ZERO);

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.CANCELLED);
        assertThat(occurrence.refundedAmount()).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("cancelling a paid occurrence records what went back")
    void cancelAfterPaymentKeepsRefund() {
        BookingOccurrence occurrence = occurrence();
        occurrence.markPaid("pay-1");

        occurrence.cancel(Money.of(200));

        assertThat(occurrence.status()).isEqualTo(OccurrenceStatus.CANCELLED);
        assertThat(occurrence.refundedAmount()).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("a served visit is final")
    void completedIsTerminal() {
        BookingOccurrence occurrence = occurrence();
        occurrence.markPaid("pay-1");
        occurrence.markCompleted();

        assertThatThrownBy(() -> occurrence.cancel(Money.of(400)))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> occurrence.markPaid("pay-2"))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("a cancelled visit is final")
    void cancelledIsTerminal() {
        BookingOccurrence occurrence = occurrence();
        occurrence.cancel(Money.ZERO);

        assertThatThrownBy(() -> occurrence.markPaid("pay-1"))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(occurrence::markCompleted)
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> occurrence.cancel(Money.ZERO))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("paying twice is rejected")
    void cannotPayTwice() {
        BookingOccurrence occurrence = occurrence();
        occurrence.markPaid("pay-1");

        assertThatThrownBy(() -> occurrence.markPaid("pay-2"))
                .isInstanceOf(InvalidStateTransitionException.class);

        assertThat(occurrence.paymentId()).isEqualTo("pay-1");
    }
}
