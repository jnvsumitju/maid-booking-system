package com.rupeek.maid.api;

import com.rupeek.maid.dto.*;
import com.rupeek.maid.service.BookingService;
import com.rupeek.maid.service.CancellationService;
import com.rupeek.maid.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Booking, payment, cancellation and completion of a booking. */
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final CancellationService cancellationService;

    public BookingController(BookingService bookingService,
                             PaymentService paymentService,
                             CancellationService cancellationService) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.cancellationService = cancellationService;
    }

    @PostMapping
    public ResponseEntity<BookingResponseDTO> book(@Valid @RequestBody CreateBookingRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(BookingResponseDTO.from(bookingService.book(request.toBO())));
    }

    @GetMapping("/{bookingId}")
    public BookingResponseDTO get(@PathVariable String bookingId) {
        return BookingResponseDTO.from(bookingService.findById(bookingId));
    }

    @GetMapping
    public List<BookingResponseDTO> listForCustomer(@RequestParam String customerId) {
        return bookingService.findByCustomer(customerId).stream().map(BookingResponseDTO::from).toList();
    }

    @PostMapping("/{bookingId}/payments")
    public PaymentResponseDTO pay(@PathVariable String bookingId, @Valid @RequestBody PayBookingRequestDTO request) {
        return PaymentResponseDTO.from(paymentService.pay(bookingId, request.occurrenceSequence(),
                request.method(), request.idempotencyKey()));
    }

    @GetMapping("/{bookingId}/payments")
    public List<PaymentResponseDTO> payments(@PathVariable String bookingId) {
        return paymentService.paymentsOf(bookingId).stream().map(PaymentResponseDTO::from).toList();
    }

    @PostMapping("/{bookingId}/cancellations")
    public CancellationResponseDTO cancel(@PathVariable String bookingId,
                                          @Valid @RequestBody CancelBookingRequestDTO request) {
        return CancellationResponseDTO.from(
                cancellationService.cancel(bookingId, request.scope(), request.occurrenceSequence()));
    }

    @PostMapping("/{bookingId}/occurrences/{sequence}/completion")
    public BookingResponseDTO complete(@PathVariable String bookingId, @PathVariable int sequence) {
        return BookingResponseDTO.from(bookingService.completeOccurrence(bookingId, sequence));
    }
}
