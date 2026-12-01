package com.rupeek.maid.service;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.booking.CancellationScope;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.bo.CancellationResultBO;
import com.rupeek.maid.service.strategy.RefundPolicy;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cancels a single occurrence or a whole series: works out the refund from the
 * {@link RefundPolicy}, returns the money, and — crucially — puts the slots back on the market.
 */
@Service
public class CancellationService {

    private final BookingRepository bookingRepository;
    private final AvailabilityService availabilityService;
    private final PaymentService paymentService;
    private final RefundPolicy refundPolicy;
    private final Clock clock;

    public CancellationService(BookingRepository bookingRepository,
                               AvailabilityService availabilityService,
                               PaymentService paymentService,
                               RefundPolicy refundPolicy,
                               Clock clock) {
        this.bookingRepository = bookingRepository;
        this.availabilityService = availabilityService;
        this.paymentService = paymentService;
        this.refundPolicy = refundPolicy;
        this.clock = clock;
    }

    public CancellationResultBO cancel(String bookingId, CancellationScope scope, Integer sequence) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));

        List<BookingOccurrence> targets = resolveTargets(booking, scope, sequence);
        LocalDateTime now = LocalDateTime.now(clock);

        Money totalRefund = Money.ZERO;
        List<Integer> cancelled = new ArrayList<>(targets.size());
        List<TimeSlot> freedSlots = new ArrayList<>(targets.size());

        for (BookingOccurrence occurrence : targets) {
            if (occurrence.slot().hasEndedBy(now)) {
                throw new InvalidStateTransitionException(
                        "Occurrence #" + occurrence.sequence() + " is already in the past and cannot be cancelled");
            }
            Money refund = occurrence.isPaid()
                    ? refundPolicy.refundFor(occurrence.price(), Duration.between(now, occurrence.slot().start()))
                    : Money.ZERO;
            Money refunded = occurrence.isPaid()
                    ? paymentService.refundForOccurrence(bookingId, occurrence, refund)
                    : Money.ZERO;

            booking.cancelOccurrence(occurrence.sequence(), refunded);
            totalRefund = totalRefund.plus(refunded);
            cancelled.add(occurrence.sequence());
            freedSlots.add(occurrence.slot());
        }

        availabilityService.releaseAll(booking.maidId(), freedSlots);
        bookingRepository.save(booking);
        return new CancellationResultBO(bookingId, booking.status(), cancelled, totalRefund);
    }

    private List<BookingOccurrence> resolveTargets(Booking booking, CancellationScope scope, Integer sequence) {
        if (scope == CancellationScope.SERIES) {
            List<BookingOccurrence> active = booking.activeOccurrences();
            if (active.isEmpty()) {
                throw new InvalidStateTransitionException(
                        "Booking " + booking.id() + " has no active occurrence left to cancel");
            }
            return active;
        }
        if (sequence == null) {
            if (booking.occurrences().size() > 1) {
                throw new InvalidRequestException(
                        "occurrenceSequence is required when cancelling a single occurrence of a recurring booking");
            }
            return List.of(booking.occurrence(1));
        }
        return List.of(booking.occurrence(sequence));
    }
}
