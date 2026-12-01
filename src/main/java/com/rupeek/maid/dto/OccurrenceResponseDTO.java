package com.rupeek.maid.dto;

import com.rupeek.maid.domain.booking.BookingOccurrence;
import com.rupeek.maid.domain.booking.OccurrenceStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OccurrenceResponseDTO(int sequence,
                                    LocalDateTime start,
                                    LocalDateTime end,
                                    BigDecimal price,
                                    OccurrenceStatus status,
                                    String paymentId,
                                    BigDecimal refundedAmount) {

    public static OccurrenceResponseDTO from(BookingOccurrence occurrence) {
        return new OccurrenceResponseDTO(occurrence.sequence(), occurrence.slot().start(), occurrence.slot().end(),
                occurrence.price().amount(), occurrence.status(), occurrence.paymentId(),
                occurrence.refundedAmount().amount());
    }
}
