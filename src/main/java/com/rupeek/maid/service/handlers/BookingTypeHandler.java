package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;

import java.util.List;

/**
 * The extension point for booking types. A handler turns a request into the concrete slots the
 * booking occupies and validates the fields its type requires; everything after that
 * (inventory, pricing, persistence) is shared by {@link BookingService}.
 *
 * <p>Adding "next available this week" or "monthly deep clean" means adding one class.
 */
public interface BookingTypeHandler {

    BookingType supports();

    /** @return one slot for single bookings, many for recurring ones. */
    List<TimeSlot> resolveSlots(BookingRequestBO request);
}
