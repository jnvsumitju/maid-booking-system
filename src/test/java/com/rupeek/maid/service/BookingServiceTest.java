package com.rupeek.maid.service;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.booking.BookingStatus;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.OccurrenceStatus;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.exception.SlotUnavailableException;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.InMemoryBookingRepository;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.handlers.BookingTypeHandler;
import com.rupeek.maid.service.handlers.BookingTypeHandlerRegistry;
import com.rupeek.maid.service.handlers.InstantBookingHandler;
import com.rupeek.maid.service.handlers.RecurringBookingHandler;
import com.rupeek.maid.service.handlers.ScheduledBookingHandler;
import com.rupeek.maid.service.strategy.HourlyRatePricing;
import com.rupeek.maid.service.strategy.PricingStrategy;
import com.rupeek.maid.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;

import static com.rupeek.maid.testsupport.MaidBuilder.MONDAY_NINE_TO_SIX;
import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Orchestration: the handler resolves slots, inventory is taken before anything is priced or
 * stored, and a failure anywhere after the hold must give the slots back.
 *
 * <p>The maid works Mondays and Tuesdays 09:00-18:00 at 200/hour; "now" is Monday 10:00.
 */
class BookingServiceTest {

    private static final LocalDateTime NOW = MONDAY.atTime(10, 0);

    private final Clock clock = clockAt(NOW);

    private MaidRepository maidRepository;
    private BookingRepository bookingRepository;
    private AvailabilityService availabilityService;
    private BookingTypeHandlerRegistry handlers;
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        maidRepository = new InMemoryMaidRepository();
        maidRepository.save(aMaid().withId("maid-1")
                .offering(ServiceType.CLEANING, ServiceType.COOKING)
                .withHourlyRate(200)
                .working(MONDAY_NINE_TO_SIX,
                        new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                .build());
        bookingRepository = new InMemoryBookingRepository();
        availabilityService = new AvailabilityService(maidRepository);
        handlers = new BookingTypeHandlerRegistry(List.of(
                new InstantBookingHandler(clock),
                new ScheduledBookingHandler(clock),
                new RecurringBookingHandler(clock)));
        bookingService = serviceWith(handlers, new HourlyRatePricing());
    }

    private BookingService serviceWith(BookingTypeHandlerRegistry handlers, PricingStrategy pricing) {
        return new BookingService(maidRepository, bookingRepository, handlers, availabilityService,
                pricing, new SequentialIdGenerator(), clock);
    }

    private BookingRequestBO scheduled(LocalDateTime startAt, Duration duration) {
        return new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING, BookingType.SCHEDULED,
                startAt, duration, null);
    }

    @Nested
    @DisplayName("booking")
    class Booking_ {

        @Test
        @DisplayName("a scheduled visit is priced, held and stored as a pending booking")
        void booksAScheduledVisit() {
            Booking booking = bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));

            assertThat(booking.id()).isEqualTo("bkg-1");
            assertThat(booking.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
            assertThat(booking.customerId()).isEqualTo("cust-1");
            assertThat(booking.maidId()).isEqualTo("maid-1");
            assertThat(booking.serviceType()).isEqualTo(ServiceType.CLEANING);
            assertThat(booking.type()).isEqualTo(BookingType.SCHEDULED);
            assertThat(booking.createdAt()).isEqualTo(clock.instant());
            assertThat(booking.occurrences()).extracting(BookingOccurrence::sequence).containsExactly(1);
            assertThat(booking.slots()).containsExactly(onMonday(14, 16));
            assertThat(booking.totalPrice()).isEqualTo(Money.of(400));

            assertThat(bookingRepository.findById("bkg-1")).contains(booking);
            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isFalse();
        }

        @Test
        @DisplayName("an instant booking takes the current hour")
        void booksAnInstantVisit() {
            BookingRequestBO request = new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING,
                    BookingType.INSTANT, null, null, null);

            Booking booking = bookingService.book(request);

            assertThat(booking.slots()).containsExactly(onMonday(10, 11));
            assertThat(booking.totalPrice()).isEqualTo(Money.of(200));
        }

        @Test
        @DisplayName("a recurring booking becomes one priced occurrence per visit")
        void booksARecurringSeries() {
            RecurrenceRule rule = new RecurrenceRule(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
                    LocalTime.of(14, 0), Duration.ofHours(2), MONDAY, TUESDAY);
            BookingRequestBO request = new BookingRequestBO("cust-1", "maid-1", ServiceType.CLEANING,
                    BookingType.RECURRING, null, null, rule);

            Booking booking = bookingService.book(request);

            assertThat(booking.occurrences()).extracting(BookingOccurrence::sequence).containsExactly(1, 2);
            assertThat(booking.slots()).containsExactly(onMonday(14, 16), on(TUESDAY, 14, 16));
            assertThat(booking.totalPrice()).isEqualTo(Money.of(800));
            assertThat(booking.recurrence()).contains(rule);
            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isFalse();
            assertThat(availabilityService.isAvailable("maid-1", on(TUESDAY, 14, 16))).isFalse();
        }

        @Test
        @DisplayName("each occurrence is priced by the pricing strategy, whatever it says")
        void pricesThroughTheStrategy() {
            BookingService service = serviceWith(handlers, (maid, slot) -> Money.of(99));

            Booking booking = service.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));

            assertThat(booking.occurrence(1).price()).isEqualTo(Money.of(99));
        }

        @Test
        @DisplayName("ids come from the id generator")
        void generatesBookingIds() {
            bookingService.book(scheduled(MONDAY.atTime(11, 0), Duration.ofHours(1)));
            Booking second = bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(1)));

            assertThat(second.id()).isEqualTo("bkg-2");
        }
    }

    @Nested
    @DisplayName("rejected requests")
    class Rejections {

        @Test
        @DisplayName("an unknown maid is reported as not found")
        void unknownMaid() {
            BookingRequestBO request = new BookingRequestBO("cust-1", "ghost", ServiceType.CLEANING,
                    BookingType.SCHEDULED, MONDAY.atTime(14, 0), Duration.ofHours(2), null);

            assertThatThrownBy(() -> bookingService.book(request))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("ghost");

            assertThat(bookingRepository.findByCustomerId("cust-1")).isEmpty();
        }

        @Test
        @DisplayName("a maid is not booked for a service she does not offer")
        void serviceNotOffered() {
            BookingRequestBO request = new BookingRequestBO("cust-1", "maid-1", ServiceType.LAUNDRY,
                    BookingType.SCHEDULED, MONDAY.atTime(14, 0), Duration.ofHours(2), null);

            assertThatThrownBy(() -> bookingService.book(request))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("does not offer LAUNDRY");

            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isTrue();
        }

        @Test
        @DisplayName("a booking type with no handler is rejected before any slot is held")
        void unsupportedBookingType() {
            BookingTypeHandlerRegistry onlyInstant =
                    new BookingTypeHandlerRegistry(List.of(new InstantBookingHandler(clock)));
            BookingService service = serviceWith(onlyInstant, new HourlyRatePricing());

            assertThatThrownBy(() -> service.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2))))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("Unsupported booking type");

            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isTrue();
        }

        @Test
        @DisplayName("a taken slot cannot be booked twice and stores nothing")
        void slotAlreadyTaken() {
            availabilityService.reserveAll("maid-1", List.of(onMonday(14, 16)));

            assertThatThrownBy(() -> bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2))))
                    .isInstanceOf(SlotUnavailableException.class);

            assertThat(bookingRepository.findByCustomerId("cust-1")).isEmpty();
        }

        @Test
        @DisplayName("the handler's own validation still applies")
        void handlerValidationApplies() {
            assertThatThrownBy(() -> bookingService.book(scheduled(MONDAY.atTime(8, 0), Duration.ofHours(2))))
                    .isInstanceOf(InvalidRequestException.class)
                    .hasMessageContaining("must be in the future");
        }

        @Test
        @DisplayName("if anything fails after the hold, the slots go back on the market")
        void releasesSlotsWhenBookingFails() {
            PricingStrategy exploding = (maid, slot) -> {
                throw new IllegalStateException("pricing is down");
            };
            BookingService service = serviceWith(handlers, exploding);

            assertThatThrownBy(() -> service.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("pricing is down");

            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isTrue();
            assertThat(bookingRepository.findByCustomerId("cust-1")).isEmpty();
        }
    }

    @Nested
    @DisplayName("reading and completing")
    class ReadingAndCompleting {

        @Test
        @DisplayName("a booking can be read back by id")
        void findsById() {
            Booking booked = bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));

            assertThat(bookingService.findById("bkg-1")).isSameAs(booked);
        }

        @Test
        @DisplayName("an unknown booking is reported as not found")
        void findByIdUnknown() {
            assertThatThrownBy(() -> bookingService.findById("ghost"))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("Booking not found: ghost");
        }

        @Test
        @DisplayName("a customer only sees their own bookings")
        void findsByCustomer() {
            bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));
            bookingService.book(new BookingRequestBO("cust-2", "maid-1", ServiceType.COOKING,
                    BookingType.SCHEDULED, MONDAY.atTime(16, 0), Duration.ofHours(1), null));

            assertThat(bookingService.findByCustomer("cust-1")).extracting(Booking::id).containsExactly("bkg-1");
            assertThat(bookingService.findByCustomer("cust-2")).extracting(Booking::id).containsExactly("bkg-2");
            assertThat(bookingService.findByCustomer("cust-3")).isEmpty();
        }

        @Test
        @DisplayName("a paid visit can be marked as served")
        void completesAPaidVisit() {
            Booking booking = bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));
            booking.recordPayment(1, "pay-1");

            Booking completed = bookingService.completeOccurrence("bkg-1", 1);

            assertThat(completed.occurrence(1).status()).isEqualTo(OccurrenceStatus.COMPLETED);
            assertThat(completed.status()).isEqualTo(BookingStatus.COMPLETED);
        }

        @Test
        @DisplayName("an unpaid visit cannot be marked as served")
        void cannotCompleteAnUnpaidVisit() {
            bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));

            assertThatThrownBy(() -> bookingService.completeOccurrence("bkg-1", 1))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }

        @Test
        @DisplayName("a served visit keeps its slot consumed")
        void completingKeepsTheSlotConsumed() {
            Booking booking = bookingService.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2)));
            booking.recordPayment(1, "pay-1");

            bookingService.completeOccurrence("bkg-1", 1);

            assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isFalse();
        }
    }

    @Test
    @DisplayName("an unused handler is never asked to resolve slots")
    void onlyTheMatchingHandlerRuns() {
        BookingTypeHandler neverCalled = new BookingTypeHandler() {
            @Override
            public BookingType supports() {
                return BookingType.RECURRING;
            }

            @Override
            public List<TimeSlot> resolveSlots(BookingRequestBO request) {
                throw new AssertionError("the recurring handler must not run for a scheduled booking");
            }
        };
        BookingService service = serviceWith(
                new BookingTypeHandlerRegistry(List.of(new ScheduledBookingHandler(clock), neverCalled)),
                new HourlyRatePricing());

        assertThat(service.book(scheduled(MONDAY.atTime(14, 0), Duration.ofHours(2))).slots())
                .containsExactly(onMonday(14, 16));
    }
}
