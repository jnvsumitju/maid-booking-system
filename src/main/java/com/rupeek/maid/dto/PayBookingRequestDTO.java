package com.rupeek.maid.dto;

import com.rupeek.maid.domain.payment.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PayBookingRequestDTO(@NotNull PaymentMethod method,
                                /* null means "the next unpaid visit" */
                                @Positive Integer occurrenceSequence,
                                   @NotBlank String idempotencyKey) {
}
