package com.rupeek.maid.dto;

import com.rupeek.maid.domain.booking.CancellationScope;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CancelBookingRequestDTO(@NotNull CancellationScope scope,
                                      @Positive Integer occurrenceSequence) {
}
