package com.rupeek.maid.service.handlers;

import com.rupeek.maid.bo.BookingRequestBO;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.booking.BookingType;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingTypeHandlerRegistryTest {

    /** A handler that claims a type and resolves nothing: the registry only cares about the type. */
    private record StubHandler(BookingType type) implements BookingTypeHandler {

        @Override
        public BookingType supports() {
            return type;
        }

        @Override
        public List<TimeSlot> resolveSlots(BookingRequestBO request) {
            return List.of();
        }
    }

    @Test
    @DisplayName("resolves each registered type to its own handler")
    void resolvesRegisteredTypes() {
        BookingTypeHandler instant = new StubHandler(BookingType.INSTANT);
        BookingTypeHandler scheduled = new StubHandler(BookingType.SCHEDULED);

        BookingTypeHandlerRegistry registry = new BookingTypeHandlerRegistry(List.of(instant, scheduled));

        assertThat(registry.handlerFor(BookingType.INSTANT)).isSameAs(instant);
        assertThat(registry.handlerFor(BookingType.SCHEDULED)).isSameAs(scheduled);
    }

    @Test
    @DisplayName("a type nobody handles is a bad request, not a null handler")
    void rejectsUnhandledType() {
        BookingTypeHandlerRegistry registry =
                new BookingTypeHandlerRegistry(List.of(new StubHandler(BookingType.INSTANT)));

        assertThatThrownBy(() -> registry.handlerFor(BookingType.RECURRING))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unsupported booking type: RECURRING");
    }

    @Test
    @DisplayName("two handlers for one type fail fast instead of shadowing each other")
    void rejectsDuplicateHandlers() {
        List<BookingTypeHandler> duplicates =
                List.of(new StubHandler(BookingType.INSTANT), new StubHandler(BookingType.INSTANT));

        assertThatThrownBy(() -> new BookingTypeHandlerRegistry(duplicates))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Two handlers registered for booking type INSTANT");
    }

    @Test
    @DisplayName("an empty registry answers nothing")
    void emptyRegistry() {
        BookingTypeHandlerRegistry registry = new BookingTypeHandlerRegistry(List.of());

        assertThatThrownBy(() -> registry.handlerFor(BookingType.INSTANT))
                .isInstanceOf(InvalidRequestException.class);
    }
}
