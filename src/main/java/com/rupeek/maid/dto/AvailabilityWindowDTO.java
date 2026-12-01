package com.rupeek.maid.dto;

import com.rupeek.maid.domain.maid.AvailabilityWindow;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record AvailabilityWindowDTO(@NotNull DayOfWeek day,
                                    @NotNull LocalTime from,
                                    @NotNull LocalTime to) {

    public AvailabilityWindow toDomain() {
        return new AvailabilityWindow(day, from, to);
    }

    public static AvailabilityWindowDTO from(AvailabilityWindow window) {
        return new AvailabilityWindowDTO(window.day(), window.from(), window.to());
    }
}
