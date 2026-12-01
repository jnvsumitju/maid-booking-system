package com.rupeek.maid.testsupport;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.maid.ServiceType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds bookings in a given state. Occurrences are numbered in the order they are added, and
 * {@code paid}/{@code completed}/{@code cancelled} drive them through the real state machine so
 * a fixture can never represent a state the aggregate would refuse.
 */
public final class BookingBuilder {

    private String id = "bkg-1";
    private String customerId = "cust-1";
    private String maidId = "maid-1";
    private ServiceType serviceType = ServiceType.CLEANING;
    private BookingType type = BookingType.SCHEDULED;
    private RecurrenceRule recurrence;
    private Instant createdAt = Instant.parse("2026-12-01T00:00:00Z");
    private final List<Occurrence> occurrences = new ArrayList<>();

    private record Occurrence(TimeSlot slot, Money price, boolean paid, boolean completed) {
    }

    private BookingBuilder() {
    }

    public static BookingBuilder aBooking() {
        return new BookingBuilder();
    }

    public BookingBuilder withId(String id) {
        this.id = id;
        return this;
    }

    public BookingBuilder forCustomer(String customerId) {
        this.customerId = customerId;
        return this;
    }

    public BookingBuilder forMaid(String maidId) {
        this.maidId = maidId;
        return this;
    }

    public BookingBuilder of(ServiceType serviceType) {
        this.serviceType = serviceType;
        return this;
    }

    public BookingBuilder ofType(BookingType type) {
        this.type = type;
        return this;
    }

    public BookingBuilder recurring(RecurrenceRule recurrence) {
        this.type = BookingType.RECURRING;
        this.recurrence = recurrence;
        return this;
    }

    public BookingBuilder createdAt(Instant createdAt) {
        this.createdAt = createdAt;
        return this;
    }

    /** An occurrence still awaiting payment. */
    public BookingBuilder withOccurrence(TimeSlot slot, Money price) {
        occurrences.add(new Occurrence(slot, price, false, false));
        return this;
    }

    public BookingBuilder withPaidOccurrence(TimeSlot slot, Money price) {
        occurrences.add(new Occurrence(slot, price, true, false));
        return this;
    }

    public BookingBuilder withCompletedOccurrence(TimeSlot slot, Money price) {
        occurrences.add(new Occurrence(slot, price, true, true));
        return this;
    }

    public Booking build() {
        if (occurrences.isEmpty()) {
            withOccurrence(Slots.onMonday(10, 12), Money.of(400));
        }

        List<BookingOccurrence> built = new ArrayList<>(occurrences.size());
        for (int i = 0; i < occurrences.size(); i++) {
            built.add(new BookingOccurrence(i + 1, occurrences.get(i).slot(), occurrences.get(i).price()));
        }

        Booking booking = new Booking(id, customerId, maidId, serviceType, type, recurrence, built, createdAt);

        for (int i = 0; i < occurrences.size(); i++) {
            Occurrence wanted = occurrences.get(i);
            if (wanted.paid()) {
                booking.recordPayment(i + 1, "pay-" + (i + 1));
            }
            if (wanted.completed()) {
                booking.completeOccurrence(i + 1);
            }
        }
        return booking;
    }

    /** The slots this builder will put on the booking, in order. */
    public List<TimeSlot> slots() {
        return occurrences.stream().map(Occurrence::slot).toList();
    }
}
