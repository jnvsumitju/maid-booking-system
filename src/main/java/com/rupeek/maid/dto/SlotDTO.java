package com.rupeek.maid.dto;

import com.rupeek.maid.domain.TimeSlot;

import java.time.LocalDateTime;

public record SlotDTO(LocalDateTime start, LocalDateTime end) {

    public static SlotDTO from(TimeSlot slot) {
        return new SlotDTO(slot.start(), slot.end());
    }
}
