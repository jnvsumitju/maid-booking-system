package com.rupeek.maid.bo;

import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.booking.RecurrenceRule;
import com.rupeek.maid.domain.maid.ServiceType;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Everything needed to book, for any booking type. Type-specific fields are optional here and
 * validated by the handler that owns that type — so adding a type does not widen this record's
 * validation logic.
 */
public record BookingRequestBO(String customerId,
                               String maidId,
                               ServiceType serviceType,
                               BookingType type,
                               LocalDateTime startAt,
                               Duration duration,
                               RecurrenceRule recurrence) {

    public BookingRequestBO {
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(maidId, "maidId");
        Objects.requireNonNull(serviceType, "serviceType");
        Objects.requireNonNull(type, "type");
    }
}
