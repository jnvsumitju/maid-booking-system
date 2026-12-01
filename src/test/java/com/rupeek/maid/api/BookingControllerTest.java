package com.rupeek.maid.api;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.repository.BookingRepository;
import com.rupeek.maid.repository.InMemoryBookingRepository;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.InMemoryPaymentRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.repository.PaymentRepository;
import com.rupeek.maid.service.AvailabilityService;
import com.rupeek.maid.service.BookingService;
import com.rupeek.maid.service.CancellationService;
import com.rupeek.maid.service.PaymentService;
import com.rupeek.maid.service.handlers.BookingTypeHandlerRegistry;
import com.rupeek.maid.service.handlers.InstantBookingHandler;
import com.rupeek.maid.service.handlers.RecurringBookingHandler;
import com.rupeek.maid.service.handlers.ScheduledBookingHandler;
import com.rupeek.maid.service.payment.PaymentGateway;
import com.rupeek.maid.service.payment.PaymentGatewayRegistry;
import com.rupeek.maid.service.payment.gateway.WalletPaymentGateway;
import com.rupeek.maid.service.strategy.HourlyRatePricing;
import com.rupeek.maid.service.strategy.TieredNoticeRefundPolicy;
import com.rupeek.maid.testsupport.RecordingGateway;
import com.rupeek.maid.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static com.rupeek.maid.testsupport.MaidBuilder.MONDAY_NINE_TO_SIX;
import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.MONDAY;
import static com.rupeek.maid.testsupport.Slots.clockAt;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole write path over real services: book, pay, cancel, complete. "Now" is Monday
 * 2026-12-07 10:00 and the maid works Mondays and Tuesdays 09:00-18:00 at 200/hour.
 */
class BookingControllerTest {

    private final Clock clock = clockAt(MONDAY.atTime(10, 0));

    private final MaidRepository maidRepository = new InMemoryMaidRepository();
    private final BookingRepository bookingRepository = new InMemoryBookingRepository();
    private final PaymentRepository paymentRepository = new InMemoryPaymentRepository();
    private final AvailabilityService availabilityService = new AvailabilityService(maidRepository);
    private final RecordingGateway cardGateway =
            RecordingGateway.forMethod(PaymentMethod.CARD).withChargeReference("card_ref_1");
    private final WalletPaymentGateway walletGateway = new WalletPaymentGateway();

    private final MockMvc mockMvc;

    BookingControllerTest() {
        maidRepository.save(aMaid().withId("maid-1")
                .offering(ServiceType.CLEANING, ServiceType.COOKING)
                .withHourlyRate(200)
                .working(MONDAY_NINE_TO_SIX,
                        new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                .build());

        BookingTypeHandlerRegistry handlers = new BookingTypeHandlerRegistry(List.of(
                new InstantBookingHandler(clock),
                new ScheduledBookingHandler(clock),
                new RecurringBookingHandler(clock)));
        BookingService bookingService = new BookingService(maidRepository, bookingRepository, handlers,
                availabilityService, new HourlyRatePricing(), new SequentialIdGenerator(), clock);
        List<PaymentGateway> gateways = List.of(cardGateway, walletGateway);
        PaymentService paymentService = new PaymentService(bookingRepository, paymentRepository,
                new PaymentGatewayRegistry(gateways), new SequentialIdGenerator(), clock);
        CancellationService cancellationService = new CancellationService(bookingRepository, availabilityService,
                paymentService, new TieredNoticeRefundPolicy(24, 4), clock);

        this.mockMvc = MockMvcBuilders
                .standaloneSetup(new BookingController(bookingService, paymentService, cancellationService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    private static final String SCHEDULED_BODY = """
            {
              "customerId": "cust-1",
              "maidId": "maid-1",
              "serviceType": "CLEANING",
              "type": "SCHEDULED",
              "startAt": "2026-12-07T14:00:00",
              "durationMinutes": 120
            }
            """;

    private static final String RECURRING_BODY = """
            {
              "customerId": "cust-1",
              "maidId": "maid-1",
              "serviceType": "CLEANING",
              "type": "RECURRING",
              "recurrence": {
                "days": ["MONDAY", "TUESDAY"],
                "startTime": "14:00:00",
                "durationMinutes": 120,
                "from": "2026-12-07",
                "until": "2026-12-08"
              }
            }
            """;

    private void book(String body) throws Exception {
        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    private void payWithCard(String bookingId, String key) throws Exception {
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\": \"CARD\", \"idempotencyKey\": \"" + key + "\"}"))
                .andExpect(status().isOk());
    }

    @Nested
    @DisplayName("POST /bookings")
    class CreateBooking {

        @Test
        @DisplayName("a scheduled visit is created, priced and held")
        void createsAScheduledBooking() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value("bkg-1"))
                    .andExpect(jsonPath("$.customerId").value("cust-1"))
                    .andExpect(jsonPath("$.maidId").value("maid-1"))
                    .andExpect(jsonPath("$.type").value("SCHEDULED"))
                    .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                    .andExpect(jsonPath("$.totalPrice").value(400.00))
                    .andExpect(jsonPath("$.occurrences.length()").value(1))
                    .andExpect(jsonPath("$.occurrences[0].sequence").value(1))
                    .andExpect(jsonPath("$.occurrences[0].price").value(400.00))
                    .andExpect(jsonPath("$.occurrences[0].status").value("PENDING_PAYMENT"))
                    .andExpect(jsonPath("$.occurrences[0].paymentId").doesNotExist());

            org.assertj.core.api.Assertions
                    .assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16)))
                    .isFalse();
        }

        @Test
        @DisplayName("a recurring request becomes one occurrence per visit")
        void createsARecurringBooking() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(RECURRING_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.type").value("RECURRING"))
                    .andExpect(jsonPath("$.occurrences.length()").value(2))
                    .andExpect(jsonPath("$.occurrences[*].sequence")
                            .value(org.hamcrest.Matchers.contains(1, 2)))
                    .andExpect(jsonPath("$.totalPrice").value(800.00));
        }

        @Test
        @DisplayName("an instant request books the current hour")
        void createsAnInstantBooking() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "customerId": "cust-1",
                                      "maidId": "maid-1",
                                      "serviceType": "CLEANING",
                                      "type": "INSTANT"
                                    }
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.totalPrice").value(200.00))
                    .andExpect(jsonPath("$.occurrences[0].start")
                            .value(org.hamcrest.Matchers.containsString("2026-12-07T10:00")));
        }

        @Test
        @DisplayName("an unknown maid is a 404")
        void unknownMaid() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY.replace("maid-1", "ghost")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        }

        @Test
        @DisplayName("a service the maid does not offer is a 400")
        void serviceNotOffered() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY.replace("CLEANING", "LAUNDRY")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("does not offer LAUNDRY")));
        }

        @Test
        @DisplayName("a slot someone already holds is a 409")
        void slotAlreadyTaken() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("SLOT_UNAVAILABLE"));
        }

        @Test
        @DisplayName("a visit in the past is a 400 from the handler")
        void pastStartIsRejected() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY.replace("2026-12-07T14:00:00", "2026-12-07T09:00:00")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("must be in the future")));
        }

        @Test
        @DisplayName("a missing customer id is a validation failure")
        void missingCustomerId() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY.replace("\"cust-1\"", "\"\"")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("customerId")));
        }

        @Test
        @DisplayName("a non-positive duration is a validation failure")
        void nonPositiveDuration() throws Exception {
            mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                            .content(SCHEDULED_BODY.replace("\"durationMinutes\": 120", "\"durationMinutes\": 0")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("durationMinutes")));
        }
    }

    @Nested
    @DisplayName("reading bookings")
    class ReadBookings {

        @Test
        @DisplayName("a booking can be fetched by id")
        void fetchesById() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(get("/api/v1/bookings/bkg-1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("bkg-1"));
        }

        @Test
        @DisplayName("an unknown booking is a 404")
        void unknownBooking() throws Exception {
            mockMvc.perform(get("/api/v1/bookings/ghost"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Booking not found: ghost"));
        }

        @Test
        @DisplayName("a customer sees only their own bookings")
        void listsForCustomer() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(get("/api/v1/bookings").param("customerId", "cust-1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value("bkg-1"));

            mockMvc.perform(get("/api/v1/bookings").param("customerId", "cust-2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("listing without a customer id is a bad request")
        void requiresCustomerId() throws Exception {
            mockMvc.perform(get("/api/v1/bookings"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("POST /bookings/{id}/payments")
    class Payments {

        @Test
        @DisplayName("paying confirms the booking and returns the payment")
        void paysABooking() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\", \"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("pay-1"))
                    .andExpect(jsonPath("$.bookingId").value("bkg-1"))
                    .andExpect(jsonPath("$.occurrenceSequence").value(1))
                    .andExpect(jsonPath("$.amount").value(400.00))
                    .andExpect(jsonPath("$.method").value("CARD"))
                    .andExpect(jsonPath("$.status").value("SUCCESS"))
                    .andExpect(jsonPath("$.gatewayReference").value("card_ref_1"))
                    .andExpect(jsonPath("$.refundedAmount").value(0.00));

            mockMvc.perform(get("/api/v1/bookings/bkg-1"))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.occurrences[0].status").value("PAID"))
                    .andExpect(jsonPath("$.occurrences[0].paymentId").value("pay-1"));
        }

        @Test
        @DisplayName("replaying an idempotency key does not charge again")
        void replaysTheSamePayment() throws Exception {
            book(SCHEDULED_BODY);
            payWithCard("bkg-1", "key-1");

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\", \"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("pay-1"));

            mockMvc.perform(get("/api/v1/bookings/bkg-1/payments"))
                    .andExpect(jsonPath("$.length()").value(1));
        }

        @Test
        @DisplayName("a declined charge is a 402")
        void declinedPaymentIs402() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"WALLET\", \"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("insufficient wallet balance")));

            mockMvc.perform(get("/api/v1/bookings/bkg-1"))
                    .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
        }

        @Test
        @DisplayName("a payment without an idempotency key is a validation failure")
        void requiresIdempotencyKey() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message")
                            .value(org.hamcrest.Matchers.containsString("idempotencyKey")));
        }

        @Test
        @DisplayName("an occurrence sequence of zero is a validation failure")
        void rejectsNonPositiveSequence() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\", \"occurrenceSequence\": 0, "
                                    + "\"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        }

        @Test
        @DisplayName("different keys pay for different visits of a series")
        void differentKeysChargeSeparately() throws Exception {
            book(RECURRING_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\", \"occurrenceSequence\": 1, "
                                    + "\"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("pay-1"))
                    .andExpect(jsonPath("$.occurrenceSequence").value(1));

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"CARD\", \"occurrenceSequence\": 2, "
                                    + "\"idempotencyKey\": \"key-2\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("pay-2"))
                    .andExpect(jsonPath("$.occurrenceSequence").value(2));

            mockMvc.perform(get("/api/v1/bookings/bkg-1/payments"))
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[*].id")
                            .value(org.hamcrest.Matchers.containsInAnyOrder("pay-1", "pay-2")));
        }

        @Test
        @DisplayName("payments of a booking are listed")
        void listsPayments() throws Exception {
            book(SCHEDULED_BODY);
            payWithCard("bkg-1", "key-1");

            mockMvc.perform(get("/api/v1/bookings/bkg-1/payments"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value("pay-1"));
        }
    }

    @Nested
    @DisplayName("POST /bookings/{id}/cancellations")
    class Cancellations {

        @Test
        @DisplayName("cancelling four hours ahead refunds half and frees the slot")
        void cancelsWithHalfRefund() throws Exception {
            book(SCHEDULED_BODY);
            payWithCard("bkg-1", "key-1");

            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scope\": \"OCCURRENCE\", \"occurrenceSequence\": 1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.bookingId").value("bkg-1"))
                    .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"))
                    .andExpect(jsonPath("$.cancelledOccurrences")
                            .value(org.hamcrest.Matchers.contains(1)))
                    .andExpect(jsonPath("$.totalRefund").value(200.00));

            org.assertj.core.api.Assertions
                    .assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16)))
                    .isTrue();
        }

        @Test
        @DisplayName("cancelling a wallet-paid visit puts the refund back in the wallet")
        void refundsIntoTheWallet() throws Exception {
            walletGateway.credit("cust-1", Money.of(1_000));
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/payments").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"method\": \"WALLET\", \"idempotencyKey\": \"key-1\"}"))
                    .andExpect(status().isOk());
            assertThat(walletGateway.balanceOf("cust-1")).isEqualTo(Money.of(600));

            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scope\": \"OCCURRENCE\", \"occurrenceSequence\": 1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalRefund").value(200.00));

            // four hours' notice refunds half, and that half lands back in the wallet
            assertThat(walletGateway.balanceOf("cust-1")).isEqualTo(Money.of(800));
        }

        @Test
        @DisplayName("cancelling a whole series cancels every remaining visit")
        void cancelsASeries() throws Exception {
            book(RECURRING_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scope\": \"SERIES\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cancelledOccurrences")
                            .value(org.hamcrest.Matchers.contains(1, 2)))
                    .andExpect(jsonPath("$.totalRefund").value(0.00))
                    .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"));
        }

        @Test
        @DisplayName("cancelling again is a 409")
        void cancellingTwiceIsAConflict() throws Exception {
            book(SCHEDULED_BODY);
            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scope\": \"SERIES\"}"));

            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scope\": \"SERIES\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        }

        @Test
        @DisplayName("a cancellation without a scope is a validation failure")
        void requiresScope() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/cancellations")
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("scope")));
        }

        @Test
        @DisplayName("cancelling an unknown booking is a 404")
        void unknownBooking() throws Exception {
            mockMvc.perform(post("/api/v1/bookings/ghost/cancellations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scope\": \"SERIES\"}"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /bookings/{id}/occurrences/{sequence}/completion")
    class Completion {

        @Test
        @DisplayName("a paid visit can be marked as served")
        void completesAPaidVisit() throws Exception {
            book(SCHEDULED_BODY);
            payWithCard("bkg-1", "key-1");

            mockMvc.perform(post("/api/v1/bookings/bkg-1/occurrences/1/completion"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.occurrences[0].status").value("COMPLETED"));
        }

        @Test
        @DisplayName("an unpaid visit cannot be marked as served")
        void cannotCompleteUnpaid() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/occurrences/1/completion"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        }

        @Test
        @DisplayName("completing an unknown occurrence is a 404")
        void unknownOccurrence() throws Exception {
            book(SCHEDULED_BODY);

            mockMvc.perform(post("/api/v1/bookings/bkg-1/occurrences/9/completion"))
                    .andExpect(status().isNotFound());
        }
    }
}
