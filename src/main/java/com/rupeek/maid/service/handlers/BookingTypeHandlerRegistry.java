package com.rupeek.maid.service.handlers;

import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a booking type to its handler. Built from whatever {@link BookingTypeHandler} beans
 * exist, so registering a new type needs no edit here; duplicate registrations fail at startup
 * rather than silently shadowing each other.
 */
@Component
public class BookingTypeHandlerRegistry {

    private final Map<BookingType, BookingTypeHandler> handlers = new EnumMap<>(BookingType.class);

    public BookingTypeHandlerRegistry(List<BookingTypeHandler> handlers) {
        for (BookingTypeHandler handler : handlers) {
            BookingTypeHandler existing = this.handlers.putIfAbsent(handler.supports(), handler);
            if (existing != null) {
                throw new IllegalStateException("Two handlers registered for booking type " + handler.supports()
                        + ": " + existing.getClass().getSimpleName() + " and " + handler.getClass().getSimpleName());
            }
        }
    }

    public BookingTypeHandler handlerFor(BookingType type) {
        BookingTypeHandler handler = handlers.get(type);
        if (handler == null) {
            throw new InvalidRequestException("Unsupported booking type: " + type);
        }
        return handler;
    }
}
