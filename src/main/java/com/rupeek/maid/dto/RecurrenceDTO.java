package com.rupeek.maid.dto;

import com.rupeek.maid.domain.booking.RecurrenceRule;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;

public record RecurrenceDTO(@NotEmpty Set<DayOfWeek> days,
                            @NotNull LocalTime startTime,
                            @Positive int durationMinutes,
                            @NotNull LocalDate from,
                            @NotNull LocalDate until) {

    public RecurrenceRule toData() {
        return new RecurrenceRule(days, startTime, Duration.ofMinutes(durationMinutes), from, until);
    }
}
