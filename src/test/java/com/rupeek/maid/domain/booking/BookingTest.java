package com.rupeek.maid.domain.booking;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.ServiceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.rupeek.maid.testsupport.BookingBuilder.aBooking;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingTest {

    private Booking recurringWithTwoVisits() {
        return aBooking()
                .ofType(BookingType.RECURRING)
                .withOccurrence(onMonday(10, 12), Money.of(400))
                .withOccurrence(on(TUESDAY, 10, 12), Money.of(300))
                .build();
    }

    @Nested
    @DisplayName("construction")
    class Construction {

        @Test
        @DisplayName("a new booking is awaiting payment")
        void startsPendingPayment() {
            Booking booking = aBooking().build();

            assertThat(booking.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
            assertThat(booking.recurrence()).isEmpty();
        }

        @Test
        @DisplayName("a booking without occurrences is meaningless")
        void rejectsEmptyOccurrences() {
            assertThatThrownBy(() -> new Booking("bkg-1", "cust-1", "maid-1", ServiceType.CLEANING,
                    BookingType.SCHEDULED, null, List.of(), Instant.now()))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("at least one occurrence");
        }

        @Test
        @DisplayName("occurrences are exposed read-only")
        void occurrencesAreUnmodifiable() {
            Booking booking = aBooking().build();

            assertThatThrownBy(() -> booking.occurrences().clear())
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("asking for an occurrence that does not exist is a not-found, not a crash")
        void unknownOccurrence() {
            Booking booking = aBooking().build();

            assertThatThrownBy(() -> booking.occurrence(5))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("5");
        }
    }

    @Nested
    @DisplayName("reading the booking")
    class Reading {

        @Test
        @DisplayName("total price adds up every occurrence")
        void totalPriceSumsOccurrences() {
            assertThat(recurringWithTwoVisits().totalPrice()).isEqualTo(Money.of(700));
        }

        @Test
        @DisplayName("slots are listed in occurrence order")
        void listsSlots() {
            assertThat(recurringWithTwoVisits().slots())
                    .containsExactly(onMonday(10, 12), on(TUESDAY, 10, 12));
        }

        @Test
        @DisplayName("the next unpaid occurrence moves on as visits are paid for")
        void nextUnpaidOccurrenceWalksTheSeries() {
            Booking booking = recurringWithTwoVisits();

            assertThat(booking.nextUnpaidOccurrence()).map(BookingOccurrence::sequence).hasValue(1);

            booking.recordPayment(1, "pay-1");
            assertThat(booking.nextUnpaidOccurrence()).map(BookingOccurrence::sequence).hasValue(2);

            booking.recordPayment(2, "pay-2");
            assertThat(booking.nextUnpaidOccurrence()).isEmpty();
        }

        @Test
        @DisplayName("cancelled and completed visits drop out of the active list")
        void activeOccurrencesExcludeSettledOnes() {
            Booking booking = recurringWithTwoVisits();
            booking.recordPayment(1, "pay-1");
            booking.cancelOccurrence(2, Money.ZERO);

            assertThat(booking.activeOccurrences()).extracting(BookingOccurrence::sequence)
                    .containsExactly(1);
        }
    }

    @Nested
    @DisplayName("payment")
    class Payment {

        @Test
        @DisplayName("the first payment confirms the booking")
        void firstPaymentConfirms() {
            Booking booking = aBooking().build();

            booking.recordPayment(1, "pay-1");

            assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(booking.occurrence(1).status()).isEqualTo(OccurrenceStatus.PAID);
            assertThat(booking.occurrence(1).paymentId()).isEqualTo("pay-1");
        }

        @Test
        @DisplayName("paying a later visit of a series leaves the booking confirmed")
        void laterPaymentsKeepItConfirmed() {
            Booking booking = recurringWithTwoVisits();

            booking.recordPayment(1, "pay-1");
            booking.recordPayment(2, "pay-2");

            assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
        }
    }

    @Nested
    @DisplayName("settling the booking from its occurrences")
    class Settlement {

        @Test
        @DisplayName("cancelling the only visit cancels the booking")
        void cancellingTheOnlyVisitCancelsTheBooking() {
            Booking booking = aBooking().build();

            booking.cancelOccurrence(1, Money.ZERO);

            assertThat(booking.status()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(booking.occurrence(1).status()).isEqualTo(OccurrenceStatus.CANCELLED);
        }

        @Test
        @DisplayName("a refund is recorded on the cancelled occurrence")
        void cancellationRecordsTheRefund() {
            Booking booking = aBooking().build();
            booking.recordPayment(1, "pay-1");

            BookingOccurrence cancelled = booking.cancelOccurrence(1, Money.of(200));

            assertThat(cancelled.refundedAmount()).isEqualTo(Money.of(200));
        }

        @Test
        @DisplayName("serving the only visit completes the booking")
        void completingTheOnlyVisitCompletesTheBooking() {
            Booking booking = aBooking().build();
            booking.recordPayment(1, "pay-1");

            booking.completeOccurrence(1);

            assertThat(booking.status()).isEqualTo(BookingStatus.COMPLETED);
        }

        @Test
        @DisplayName("a series stays alive while any visit is still active")
        void seriesStaysAliveWhileVisitsRemain() {
            Booking booking = recurringWithTwoVisits();
            booking.recordPayment(1, "pay-1");

            booking.cancelOccurrence(1, Money.of(400));

            assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
        }

        @Test
        @DisplayName("cancelling every visit cancels the series")
        void cancellingEveryVisitCancelsTheSeries() {
            Booking booking = recurringWithTwoVisits();

            booking.cancelOccurrence(1, Money.ZERO);
            booking.cancelOccurrence(2, Money.ZERO);

            assertThat(booking.status()).isEqualTo(BookingStatus.CANCELLED);
        }

        @Test
        @DisplayName("a series where one visit was served completes rather than cancels")
        void servedVisitMakesTheSeriesCompleted() {
            Booking booking = recurringWithTwoVisits();
            booking.recordPayment(1, "pay-1");
            booking.completeOccurrence(1);

            booking.cancelOccurrence(2, Money.ZERO);

            assertThat(booking.status()).isEqualTo(BookingStatus.COMPLETED);
        }
    }

    @Nested
    @DisplayName("terminal bookings reject further changes")
    class TerminalGuards {

        @Test
        @DisplayName("a cancelled booking accepts nothing more")
        void cancelledBookingIsClosed() {
            Booking booking = aBooking().build();
            booking.cancelOccurrence(1, Money.ZERO);

            assertThatThrownBy(() -> booking.recordPayment(1, "pay-1"))
                    .isInstanceOf(InvalidStateTransitionException.class)
                    .hasMessageContaining("already CANCELLED");
            assertThatThrownBy(() -> booking.cancelOccurrence(1, Money.ZERO))
                    .isInstanceOf(InvalidStateTransitionException.class);
            assertThatThrownBy(() -> booking.completeOccurrence(1))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }

        @Test
        @DisplayName("a completed booking accepts nothing more")
        void completedBookingIsClosed() {
            Booking booking = aBooking().build();
            booking.recordPayment(1, "pay-1");
            booking.completeOccurrence(1);

            assertThatThrownBy(() -> booking.cancelOccurrence(1, Money.of(400)))
                    .isInstanceOf(InvalidStateTransitionException.class)
                    .hasMessageContaining("already COMPLETED");
        }
    }
}
