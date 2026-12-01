package com.rupeek.maid.domain.payment;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    private Payment successful() {
        return Payment.successful("pay-1", "bkg-1", 1, Money.of(400), PaymentMethod.CARD,
                "key-1", "card_abc", AT);
    }

    private Payment failed() {
        return Payment.failed("pay-2", "bkg-1", 1, Money.of(400), PaymentMethod.CARD,
                "key-2", "card declined", AT);
    }

    @Test
    @DisplayName("a captured payment keeps the gateway reference and nothing refunded yet")
    void successfulPayment() {
        Payment payment = successful();

        assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.isSuccessful()).isTrue();
        assertThat(payment.gatewayReference()).isEqualTo("card_abc");
        assertThat(payment.failureReason()).isNull();
        assertThat(payment.refundedAmount()).isEqualTo(Money.ZERO);
        assertThat(payment.occurrenceSequence()).isEqualTo(1);
        assertThat(payment.idempotencyKey()).isEqualTo("key-1");
        assertThat(payment.createdAt()).isEqualTo(AT);
    }

    @Test
    @DisplayName("a declined payment keeps the reason and no gateway reference")
    void failedPayment() {
        Payment payment = failed();

        assertThat(payment.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.isSuccessful()).isFalse();
        assertThat(payment.failureReason()).isEqualTo("card declined");
        assertThat(payment.gatewayReference()).isNull();
    }

    @Test
    @DisplayName("a part refund leaves the payment partially refunded")
    void partialRefund() {
        Payment payment = successful();

        payment.recordRefund(Money.of(150));

        assertThat(payment.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(payment.refundedAmount()).isEqualTo(Money.of(150));
    }

    @Test
    @DisplayName("refunding the whole amount marks the payment refunded")
    void fullRefund() {
        Payment payment = successful();

        payment.recordRefund(Money.of(400));

        assertThat(payment.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.refundedAmount()).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("part refunds accumulate until the payment is fully refunded")
    void refundsAccumulate() {
        Payment payment = successful();

        payment.recordRefund(Money.of(100));
        payment.recordRefund(Money.of(300));

        assertThat(payment.refundedAmount()).isEqualTo(Money.of(400));
        assertThat(payment.status()).isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    @DisplayName("we never refund more than was captured")
    void rejectsRefundOverTheCapturedAmount() {
        Payment payment = successful();

        assertThatThrownBy(() -> payment.recordRefund(Money.of(401)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("exceeds captured amount");

        assertThat(payment.refundedAmount()).isEqualTo(Money.ZERO);
        assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    @DisplayName("part refunds cannot add up to more than was captured either")
    void rejectsRefundsThatAddUpOverTheCapturedAmount() {
        Payment payment = successful();
        payment.recordRefund(Money.of(300));

        assertThatThrownBy(() -> payment.recordRefund(Money.of(150)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("exceeds captured amount");

        assertThat(payment.refundedAmount()).isEqualTo(Money.of(300));
        assertThat(payment.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    @Test
    @DisplayName("a fully refunded payment cannot be refunded again")
    void cannotRefundTwiceInFull() {
        Payment payment = successful();
        payment.recordRefund(Money.of(400));

        assertThatThrownBy(() -> payment.recordRefund(Money.of(1)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("REFUNDED");
    }

    @Test
    @DisplayName("money never taken cannot be given back")
    void cannotRefundAFailedPayment() {
        Payment payment = failed();

        assertThatThrownBy(() -> payment.recordRefund(Money.of(100)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("FAILED");
    }

    @Test
    @DisplayName("a refunded payment still counts as successful: the charge did go through")
    void refundedPaymentIsStillSuccessful() {
        Payment payment = successful();
        payment.recordRefund(Money.of(400));

        assertThat(payment.isSuccessful()).isTrue();
    }
}
