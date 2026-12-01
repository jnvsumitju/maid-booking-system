package com.rupeek.maid.bo;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.booking.BookingStatus;

import java.util.List;

public record CancellationResultBO(String bookingId,
                                   BookingStatus bookingStatus,
                                   List<Integer> cancelledOccurrences,
                                   Money totalRefund) {
}
