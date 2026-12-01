package com.rupeek.maid.dto;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.maid.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * One request shape for every booking type; the type's handler validates the fields it needs,
 * which is why a new type does not change this DTO's rules.
 */
public record CreateBookingRequestDTO(@NotBlank String customerId,
                                      @NotBlank String maidId,
                                      @NotNull ServiceType serviceType,
                                      @NotNull BookingType type,
                                      LocalDateTime startAt,
                                      @Positive Integer durationMinutes,
                                      @Valid RecurrenceDTO recurrence) {

    public BookingRequestBO toBO() {
        return new BookingRequestBO(customerId, maidId, serviceType, type, startAt,
                durationMinutes == null ? null : Duration.ofMinutes(durationMinutes),
                recurrence == null ? null : recurrence.toData());
    }
}
