package com.rupeek.maid.dto;

import com.rupeek.maid.domain.booking.Booking;
import com.rupeek.maid.domain.booking.BookingStatus;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.maid.ServiceType;

import java.math.BigDecimal;
import java.util.List;

public record BookingResponseDTO(String id,
                                 String customerId,
                                 String maidId,
                                 ServiceType serviceType,
                                 BookingType type,
                                 BookingStatus status,
                                 BigDecimal totalPrice,
                                 List<OccurrenceResponseDTO> occurrences) {

    public static BookingResponseDTO from(Booking booking) {
        return new BookingResponseDTO(booking.id(), booking.customerId(), booking.maidId(), booking.serviceType(),
                booking.type(), booking.status(), booking.totalPrice().amount(),
                booking.occurrences().stream().map(OccurrenceResponseDTO::from).toList());
    }
}
