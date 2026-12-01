package com.rupeek.maid.service;

import com.rupeek.maid.bo.CancellationResultBO;
import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingStatus;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.CancellationScope;
import com.rupeek.maid.domain.booking.OccurrenceStatus;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.InMemoryBookingRepository;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.strategy.RefundPolicy;
import com.rupeek.maid.service.strategy.TieredNoticeRefundPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static com.rupeek.maid.testsupport.BookingBuilder.aBooking;
import static com.rupeek.maid.testsupport.MaidBuilder.MONDAY_NINE_TO_SIX;
import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.SUNDAY;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Real repositories, availability and refund policy; only the payment gateway side is mocked,
 * since this test is about what cancellation decides, not how money moves.
 */
class CancellationServiceTest {

    private static final TimeSlot MONDAY_VISIT = onMonday(10, 12);
    private static final TimeSlot TUESDAY_VISIT = on(TUESDAY, 10, 12);

    private MaidRepository maidRepository;
    private BookingRepository bookingRepository;
    private AvailabilityService availabilityService;
    private PaymentService paymentService;
    private final RefundPolicy refundPolicy = new TieredNoticeRefundPolicy(24, 4);

    @BeforeEach
    void setUp() {
        maidRepository = new InMemoryMaidRepository();
        maidRepository.save(aMaid().withId("maid-1")
                .working(MONDAY_NINE_TO_SIX,
                        new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                .build());
        bookingRepository = new InMemoryBookingRepository();
        availabilityService = new AvailabilityService(maidRepository);

        paymentService = mock(PaymentService.class);
        // the gateway refunds exactly what the policy asked for
        when(paymentService.refundForOccurrence(any(), any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(2));
    }

    private CancellationService serviceAt(LocalDateTime now) {
        Clock clock = clockAt(now);
        return new CancellationService(bookingRepository, availabilityService, paymentService, refundPolicy, clock);
    }

    private Booking save(Booking booking) {
        availabilityService.reserveAll(booking.maidId(), booking.slots());
        return bookingRepository.save(booking);
    }

    @Test
    @DisplayName("cancelling a paid visit a day ahead refunds it in full and frees the slot")
    void fullRefundWithPlentyOfNotice() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, 1);

        assertThat(result.totalRefund()).isEqualTo(Money.of(400));
        assertThat(result.cancelledOccurrences()).containsExactly(1);
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(availabilityService.isAvailable("maid-1", MONDAY_VISIT)).isTrue();
        verify(paymentService).refundForOccurrence(eq("bkg-1"), any(), eq(Money.of(400)));
    }

    @Test
    @DisplayName("cancelling two hours before the visit refunds nothing but still frees the slot")
    void noRefundAtShortNotice() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationResultBO result = serviceAt(MONDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, 1);

        assertThat(result.totalRefund()).isEqualTo(Money.ZERO);
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(availabilityService.isAvailable("maid-1", MONDAY_VISIT)).isTrue();
        verify(paymentService).refundForOccurrence(eq("bkg-1"), any(), eq(Money.ZERO));
    }

    @Test
    @DisplayName("six hours' notice refunds half")
    void halfRefundAtMediumNotice() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationResultBO result = serviceAt(MONDAY.atTime(4, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, 1);

        assertThat(result.totalRefund()).isEqualTo(Money.of(200));
    }

    @Test
    @DisplayName("an unpaid visit needs no refund, so the gateway is never called")
    void unpaidVisitSkipsTheGateway() {
        save(aBooking().forMaid("maid-1").withOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, 1);

        assertThat(result.totalRefund()).isEqualTo(Money.ZERO);
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.CANCELLED);
        verifyNoInteractions(paymentService);
    }

    @Test
    @DisplayName("the occurrence keeps a record of what was refunded")
    void recordsTheRefundOnTheOccurrence() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        serviceAt(SUNDAY.atTime(8, 0)).cancel("bkg-1", CancellationScope.OCCURRENCE, 1);

        Booking stored = bookingRepository.findById("bkg-1").orElseThrow();
        assertThat(stored.occurrence(1).status()).isEqualTo(OccurrenceStatus.CANCELLED);
        assertThat(stored.occurrence(1).refundedAmount()).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("cancelling a series refunds every remaining visit and frees every slot")
    void seriesCancellation() {
        save(aBooking().forMaid("maid-1")
                .ofType(BookingType.RECURRING)
                .withPaidOccurrence(MONDAY_VISIT, Money.of(400))
                .withPaidOccurrence(TUESDAY_VISIT, Money.of(300))
                .build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.SERIES, null);

        assertThat(result.cancelledOccurrences()).containsExactly(1, 2);
        assertThat(result.totalRefund()).isEqualTo(Money.of(700));
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(availabilityService.isAvailable("maid-1", MONDAY_VISIT)).isTrue();
        assertThat(availabilityService.isAvailable("maid-1", TUESDAY_VISIT)).isTrue();
    }

    @Test
    @DisplayName("a series cancellation leaves visits that were already served alone")
    void seriesCancellationSkipsServedVisits() {
        save(aBooking().forMaid("maid-1")
                .ofType(BookingType.RECURRING)
                .withCompletedOccurrence(MONDAY_VISIT, Money.of(400))
                .withPaidOccurrence(TUESDAY_VISIT, Money.of(300))
                .build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.SERIES, null);

        assertThat(result.cancelledOccurrences()).containsExactly(2);
        assertThat(result.totalRefund()).isEqualTo(Money.of(300));
        // one visit was served, so the booking completes rather than cancels
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.COMPLETED);
    }

    @Test
    @DisplayName("cancelling the single occurrence of a one-off booking needs no sequence")
    void singleOccurrenceNeedsNoSequence() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, null);

        assertThat(result.cancelledOccurrences()).containsExactly(1);
    }

    @Test
    @DisplayName("cancelling one visit of a series without saying which is rejected")
    void seriesNeedsASequence() {
        save(aBooking().forMaid("maid-1")
                .ofType(BookingType.RECURRING)
                .withPaidOccurrence(MONDAY_VISIT, Money.of(400))
                .withPaidOccurrence(TUESDAY_VISIT, Money.of(300))
                .build());

        CancellationService service = serviceAt(SUNDAY.atTime(8, 0));

        assertThatThrownBy(() -> service.cancel("bkg-1", CancellationScope.OCCURRENCE, null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("occurrenceSequence is required");
    }

    @Test
    @DisplayName("cancelling one visit of a series leaves the rest booked")
    void occurrenceCancellationLeavesTheRestBooked() {
        save(aBooking().forMaid("maid-1")
                .ofType(BookingType.RECURRING)
                .withPaidOccurrence(MONDAY_VISIT, Money.of(400))
                .withPaidOccurrence(TUESDAY_VISIT, Money.of(300))
                .build());

        CancellationResultBO result = serviceAt(SUNDAY.atTime(8, 0))
                .cancel("bkg-1", CancellationScope.OCCURRENCE, 2);

        assertThat(result.cancelledOccurrences()).containsExactly(2);
        assertThat(result.bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(availabilityService.isAvailable("maid-1", MONDAY_VISIT)).isFalse();
        assertThat(availabilityService.isAvailable("maid-1", TUESDAY_VISIT)).isTrue();
    }

    @Test
    @DisplayName("a visit that has already happened cannot be cancelled")
    void cannotCancelAPastVisit() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationService service = serviceAt(MONDAY.atTime(20, 0));

        assertThatThrownBy(() -> service.cancel("bkg-1", CancellationScope.OCCURRENCE, 1))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("already in the past");

        verify(paymentService, never()).refundForOccurrence(any(), any(), any());
    }

    @Test
    @DisplayName("a booking with nothing active left cannot be cancelled again")
    void cannotCancelTwice() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());
        CancellationService service = serviceAt(SUNDAY.atTime(8, 0));
        service.cancel("bkg-1", CancellationScope.SERIES, null);

        assertThatThrownBy(() -> service.cancel("bkg-1", CancellationScope.SERIES, null))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("no active occurrence left");
    }

    @Test
    @DisplayName("an unknown booking is reported as not found")
    void unknownBooking() {
        CancellationService service = serviceAt(SUNDAY.atTime(8, 0));

        assertThatThrownBy(() -> service.cancel("ghost", CancellationScope.SERIES, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("ghost");
    }

    @Test
    @DisplayName("an unknown occurrence of a real booking is reported as not found")
    void unknownOccurrence() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationService service = serviceAt(SUNDAY.atTime(8, 0));

        assertThatThrownBy(() -> service.cancel("bkg-1", CancellationScope.OCCURRENCE, 7))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("slots are freed only once the whole cancellation succeeds")
    void keepsSlotsWhenCancellationFails() {
        save(aBooking().forMaid("maid-1").withPaidOccurrence(MONDAY_VISIT, Money.of(400)).build());

        CancellationService service = serviceAt(MONDAY.atTime(20, 0));
        assertThatThrownBy(() -> service.cancel("bkg-1", CancellationScope.SERIES, null))
                .isInstanceOf(InvalidStateTransitionException.class);

        assertThat(availabilityService.isAvailable("maid-1", MONDAY_VISIT)).isFalse();
        assertThat(bookingRepository.findById("bkg-1").orElseThrow().status())
                .isEqualTo(BookingStatus.CONFIRMED);
    }
}
