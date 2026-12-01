package com.rupeek.maid.service;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.handlers.BookingTypeHandlerRegistry;
import com.rupeek.maid.service.strategy.PricingStrategy;
import com.rupeek.maid.utils.IdGenerator;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates booking: resolve slots for the requested type, take the inventory, price it,
 * persist. The flow is identical for every booking type — only slot resolution varies, and
 * that lives behind {@link BookingTypeHandler}.
 */
@Service
public class BookingService {

    private final MaidRepository maidRepository;
    private final BookingRepository bookingRepository;
    private final BookingTypeHandlerRegistry handlers;
    private final AvailabilityService availabilityService;
    private final PricingStrategy pricingStrategy;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public BookingService(MaidRepository maidRepository,
                          BookingRepository bookingRepository,
                          BookingTypeHandlerRegistry handlers,
                          AvailabilityService availabilityService,
                          PricingStrategy pricingStrategy,
                          IdGenerator idGenerator,
                          Clock clock) {
        this.maidRepository = maidRepository;
        this.bookingRepository = bookingRepository;
        this.handlers = handlers;
        this.availabilityService = availabilityService;
        this.pricingStrategy = pricingStrategy;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public Booking book(BookingRequestBO request) {
        Maid maid = maidRepository.findById(request.maidId())
                .orElseThrow(() -> new ResourceNotFoundException("Maid", request.maidId()));
        if (!maid.offers(request.serviceType())) {
            throw new InvalidRequestException(
                    "Maid " + maid.id() + " does not offer " + request.serviceType());
        }

        List<TimeSlot> slots = handlers.handlerFor(request.type()).resolveSlots(request);

        // Inventory first: if the slots cannot be held there is nothing to price or persist.
        availabilityService.reserveAll(maid.id(), slots);
        try {
            List<BookingOccurrence> occurrences = new ArrayList<>(slots.size());
            for (int i = 0; i < slots.size(); i++) {
                TimeSlot slot = slots.get(i);
                occurrences.add(new BookingOccurrence(i + 1, slot, pricingStrategy.priceFor(maid, slot)));
            }
            Booking booking = new Booking(idGenerator.newId("bkg"), request.customerId(), maid.id(),
                    request.serviceType(), request.type(), request.recurrence(), occurrences, clock.instant());
            return bookingRepository.save(booking);
        } catch (RuntimeException e) {
            availabilityService.releaseAll(maid.id(), slots);
            throw e;
        }
    }

    public Booking findById(String bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
    }

    public List<Booking> findByCustomer(String customerId) {
        return bookingRepository.findByCustomerId(customerId);
    }

    /** Marks a visit as served; the slot stays consumed. */
    public Booking completeOccurrence(String bookingId, int sequence) {
        Booking booking = findById(bookingId);
        booking.completeOccurrence(sequence);
        return bookingRepository.save(booking);
    }
}
