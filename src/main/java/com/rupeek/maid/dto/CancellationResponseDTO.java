package com.rupeek.maid.dto;

import com.rupeek.maid.bo.CancellationResultBO;
import com.rupeek.maid.domain.booking.BookingStatus;

import java.math.BigDecimal;
import java.util.List;

public record CancellationResponseDTO(String bookingId,
                                      BookingStatus bookingStatus,
                                      List<Integer> cancelledOccurrences,
                                      BigDecimal totalRefund) {

    public static CancellationResponseDTO from(CancellationResultBO result) {
        return new CancellationResponseDTO(result.bookingId(), result.bookingStatus(),
                result.cancelledOccurrences(), result.totalRefund().amount());
    }
}
