package com.rupeek.maid.service;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.booking.BookingStatus;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.OccurrenceStatus;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.PaymentFailedException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.payment.Payment;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.domain.payment.PaymentStatus;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.InMemoryBookingRepository;
import com.rupeek.maid.repository.InMemoryPaymentRepository;
import com.rupeek.maid.repository.PaymentRepository;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.PaymentGatewayRegistry;
import com.rupeek.maid.testsupport.RecordingGateway;
import com.rupeek.maid.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.rupeek.maid.testsupport.BookingBuilder.aBooking;
import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real repositories and a recording gateway: these tests are about what we send to the
 * provider, what we store, and what the booking ends up believing.
 */
class PaymentServiceTest {

    private BookingRepository bookingRepository;
    private PaymentRepository paymentRepository;
    private RecordingGateway cardGateway;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        bookingRepository = new InMemoryBookingRepository();
        paymentRepository = new InMemoryPaymentRepository();
        cardGateway = RecordingGateway.forMethod(PaymentMethod.CARD).withChargeReference("card_ref_1");
        paymentService = newServiceWith(cardGateway);
    }

    private PaymentService newServiceWith(RecordingGateway gateway) {
        return new PaymentService(bookingRepository, paymentRepository,
                new PaymentGatewayRegistry(List.of(gateway)), new SequentialIdGenerator(),
                com.rupeek.maid.testsupport.Slots.clockAt(MONDAY.atTime(8, 0)));
    }

    private Booking singleVisitBooking() {
        return bookingRepository.save(aBooking().withOccurrence(onMonday(10, 12), Money.of(400)).build());
    }

    private Booking twoVisitBooking() {
        return bookingRepository.save(aBooking()
                .ofType(BookingType.RECURRING)
                .withOccurrence(onMonday(10, 12), Money.of(400))
                .withOccurrence(on(TUESDAY, 10, 12), Money.of(300))
                .build());
    }

    @Nested
    @DisplayName("taking money")
    class TakingMoney {

        @Test
        @DisplayName("a successful charge is stored and confirms the booking")
        void paysAnOccurrence() {
            singleVisitBooking();

            Payment payment = paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");

            assertThat(payment.id()).isEqualTo("pay-1");
            assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESS);
            assertThat(payment.amount()).isEqualTo(Money.of(400));
            assertThat(payment.method()).isEqualTo(PaymentMethod.CARD);
            assertThat(payment.gatewayReference()).isEqualTo("card_ref_1");
            assertThat(payment.occurrenceSequence()).isEqualTo(1);

            assertThat(paymentRepository.findById("pay-1")).contains(payment);

            Booking stored = bookingRepository.findById("bkg-1").orElseThrow();
            assertThat(stored.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(stored.occurrence(1).status()).isEqualTo(OccurrenceStatus.PAID);
            assertThat(stored.occurrence(1).paymentId()).isEqualTo("pay-1");
        }

        @Test
        @DisplayName("the gateway is told the booking reference, the customer and the price")
        void sendsTheRightChargeToTheGateway() {
            singleVisitBooking();

            paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");

            ChargeRequest charge = cardGateway.onlyCharge();
            assertThat(charge.referenceId()).isEqualTo("bkg-1#1");
            assertThat(charge.customerId()).isEqualTo("cust-1");
            assertThat(charge.amount()).isEqualTo(Money.of(400));
        }

        @Test
        @DisplayName("without a sequence, the next unpaid visit is charged")
        void paysTheNextUnpaidVisit() {
            twoVisitBooking();

            Payment first = paymentService.pay("bkg-1", null, PaymentMethod.CARD, "key-1");
            Payment second = paymentService.pay("bkg-1", null, PaymentMethod.CARD, "key-2");

            assertThat(first.occurrenceSequence()).isEqualTo(1);
            assertThat(first.amount()).isEqualTo(Money.of(400));
            assertThat(second.occurrenceSequence()).isEqualTo(2);
            assertThat(second.amount()).isEqualTo(Money.of(300));
            assertThat(bookingRepository.findById("bkg-1").orElseThrow().status())
                    .isEqualTo(BookingStatus.CONFIRMED);
        }

        @Test
        @DisplayName("a booking with nothing left to pay for is rejected")
        void rejectsWhenNothingIsUnpaid() {
            singleVisitBooking();
            paymentService.pay("bkg-1", null, PaymentMethod.CARD, "key-1");

            assertThatThrownBy(() -> paymentService.pay("bkg-1", null, PaymentMethod.CARD, "key-2"))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("nothing left to pay for");
        }

        @Test
        @DisplayName("an unknown booking is reported as not found")
        void unknownBooking() {
            assertThatThrownBy(() -> paymentService.pay("ghost", 1, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("ghost");
        }

        @Test
        @DisplayName("an unknown occurrence is reported as not found")
        void unknownOccurrence() {
            singleVisitBooking();

            assertThatThrownBy(() -> paymentService.pay("bkg-1", 9, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("a method with no gateway behind it is a bad request")
        void unsupportedMethod() {
            singleVisitBooking();

            assertThatThrownBy(() -> paymentService.pay("bkg-1", 1, PaymentMethod.UPI, "key-1"))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("Unsupported payment method");
        }

        @Test
        @DisplayName("payments of other bookings are not mixed in")
        void listsPaymentsOfOneBooking() {
            singleVisitBooking();
            bookingRepository.save(aBooking().withId("bkg-2")
                    .withOccurrence(onMonday(14, 16), Money.of(200)).build());

            paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");
            paymentService.pay("bkg-2", 1, PaymentMethod.CARD, "key-2");

            assertThat(paymentService.paymentsOf("bkg-1")).extracting(Payment::bookingId)
                    .containsExactly("bkg-1");
            assertThat(paymentService.paymentsOf("ghost")).isEmpty();
        }
    }

    @Nested
    @DisplayName("idempotency")
    class Idempotency {

        @Test
        @DisplayName("a retry with the same key returns the original payment and does not charge again")
        void replaysTheOriginalPayment() {
            singleVisitBooking();

            Payment first = paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");
            Payment retry = paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");

            assertThat(retry).isSameAs(first);
            assertThat(cardGateway.charges()).hasSize(1);
            assertThat(paymentService.paymentsOf("bkg-1")).hasSize(1);
        }

        @Test
        @DisplayName("a retry of a declined key fails the same way without charging again")
        void replaysTheOriginalFailure() {
            singleVisitBooking();
            RecordingGateway declining = RecordingGateway.forMethod(PaymentMethod.CARD)
                    .decliningCharge("card declined");
            PaymentService service = newServiceWith(declining);

            assertThatThrownBy(() -> service.pay("bkg-1", 1, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(PaymentFailedException.class);

            assertThatThrownBy(() -> service.pay("bkg-1", 1, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(PaymentFailedException.class)
                    .hasMessageContaining("card declined");

            assertThat(declining.charges()).hasSize(1);
        }

        @Test
        @DisplayName("an idempotency key is required")
        void requiresAnIdempotencyKey() {
            singleVisitBooking();

            assertThatThrownBy(() -> paymentService.pay("bkg-1", 1, PaymentMethod.CARD, null))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("idempotencyKey is required");

            assertThatThrownBy(() -> paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "  "))
                    .isInstanceOf(InvalidRequestException.class);

            assertThat(cardGateway.charges()).isEmpty();
        }
    }

    @Nested
    @DisplayName("declined charges")
    class DeclinedCharges {

        @Test
        @DisplayName("a decline is recorded as a failed payment and leaves the booking unpaid")
        void recordsTheFailure() {
            singleVisitBooking();
            RecordingGateway declining = RecordingGateway.forMethod(PaymentMethod.CARD)
                    .decliningCharge("insufficient funds");
            PaymentService service = newServiceWith(declining);

            assertThatThrownBy(() -> service.pay("bkg-1", 1, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(PaymentFailedException.class)
                    .hasMessageContaining("insufficient funds");

            Payment failed = paymentRepository.findByIdempotencyKey("key-1").orElseThrow();
            assertThat(failed.status()).isEqualTo(PaymentStatus.FAILED);
            assertThat(failed.failureReason()).isEqualTo("insufficient funds");
            assertThat(failed.gatewayReference()).isNull();

            Booking stored = bookingRepository.findById("bkg-1").orElseThrow();
            assertThat(stored.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
            assertThat(stored.occurrence(1).status()).isEqualTo(OccurrenceStatus.PENDING_PAYMENT);
        }

        @Test
        @DisplayName("a decline leaves the visit payable with a fresh key")
        void allowsRetryWithANewKey() {
            singleVisitBooking();
            RecordingGateway declining = RecordingGateway.forMethod(PaymentMethod.CARD)
                    .decliningCharge("try again");
            assertThatThrownBy(() -> newServiceWith(declining).pay("bkg-1", 1, PaymentMethod.CARD, "key-1"))
                    .isInstanceOf(PaymentFailedException.class);

            Payment payment = paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-2");

            assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESS);
            assertThat(bookingRepository.findById("bkg-1").orElseThrow().status())
                    .isEqualTo(BookingStatus.CONFIRMED);
        }
    }

    @Nested
    @DisplayName("refunds")
    class Refunds {

        private BookingOccurrence paidOccurrence() {
            singleVisitBooking();
            paymentService.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");
            return bookingRepository.findById("bkg-1").orElseThrow().occurrence(1);
        }

        @Test
        @DisplayName("refunding nothing never reaches the gateway")
        void zeroRefundIsANoOp() {
            BookingOccurrence occurrence = paidOccurrence();

            assertThat(paymentService.refundForOccurrence("bkg-1", occurrence, Money.ZERO))
                    .isEqualTo(Money.ZERO);
            assertThat(cardGateway.refunds()).isEmpty();
        }

        @Test
        @DisplayName("a part refund is sent to the gateway against the original charge")
        void partialRefund() {
            BookingOccurrence occurrence = paidOccurrence();

            Money refunded = paymentService.refundForOccurrence("bkg-1", occurrence, Money.of(200));

            assertThat(refunded).isEqualTo(Money.of(200));
            assertThat(cardGateway.refunds())
                    .containsExactly(new RecordingGateway.Refund("card_ref_1", Money.of(200)));

            Payment payment = paymentRepository.findById("pay-1").orElseThrow();
            assertThat(payment.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
            assertThat(payment.refundedAmount()).isEqualTo(Money.of(200));
        }

        @Test
        @DisplayName("a full refund marks the payment refunded")
        void fullRefund() {
            BookingOccurrence occurrence = paidOccurrence();

            paymentService.refundForOccurrence("bkg-1", occurrence, Money.of(400));

            assertThat(paymentRepository.findById("pay-1").orElseThrow().status())
                    .isEqualTo(PaymentStatus.REFUNDED);
        }

        @Test
        @DisplayName("a declined refund leaves the payment untouched")
        void declinedRefund() {
            singleVisitBooking();
            RecordingGateway declining = RecordingGateway.forMethod(PaymentMethod.CARD)
                    .withChargeReference("card_ref_1")
                    .decliningRefund("refund window closed");
            PaymentService service = newServiceWith(declining);
            service.pay("bkg-1", 1, PaymentMethod.CARD, "key-1");
            BookingOccurrence occurrence = bookingRepository.findById("bkg-1").orElseThrow().occurrence(1);

            assertThatThrownBy(() -> service.refundForOccurrence("bkg-1", occurrence, Money.of(400)))
                    .isInstanceOf(PaymentFailedException.class)
                    .hasMessageContaining("refund declined: refund window closed");

            Payment payment = paymentRepository.findById("pay-1").orElseThrow();
            assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESS);
            assertThat(payment.refundedAmount()).isEqualTo(Money.ZERO);
        }

        @Test
        @DisplayName("refunding a visit that was never paid for is a not-found")
        void refundWithoutAPayment() {
            Booking booking = singleVisitBooking();
            BookingOccurrence unpaid = booking.occurrence(1);

            assertThatThrownBy(() -> paymentService.refundForOccurrence("bkg-1", unpaid, Money.of(100)))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("Payment");
        }
    }
}
