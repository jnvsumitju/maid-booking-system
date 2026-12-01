package com.rupeek.maid.dto;

import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.ServiceType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public record MaidResponseDTO(String id,
                              String name,
                              Gender gender,
                              String locality,
                              Set<ServiceType> services,
                              BigDecimal hourlyRate,
                              double rating,
                              List<AvailabilityWindowDTO> availabilityWindows,
                              List<SlotDTO> bookedSlots) {

    public static MaidResponseDTO from(Maid maid) {
        return new MaidResponseDTO(maid.id(), maid.name(), maid.gender(), maid.locality(), maid.services(),
                maid.hourlyRate().amount(), maid.rating(),
                maid.workingWindows().stream().map(AvailabilityWindowDTO::from).toList(),
                maid.bookedSlots().stream().map(SlotDTO::from).toList());
    }
}
