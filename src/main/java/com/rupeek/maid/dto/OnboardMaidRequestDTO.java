package com.rupeek.maid.dto;

import com.rupeek.maid.bo.OnboardMaidBO;
import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record OnboardMaidRequestDTO(@NotBlank String name,
                                    @NotNull Gender gender,
                                    @NotBlank String locality,
                                    @NotEmpty Set<ServiceType> services,
                                    @NotNull @DecimalMin("1.0") BigDecimal hourlyRate,
                                    @Min(0) @Max(5) double rating,
                                    @NotEmpty @Valid List<AvailabilityWindowDTO> availabilityWindows) {

    public OnboardMaidBO toBO() {
        return new OnboardMaidBO(name, gender, locality, services, Money.of(hourlyRate), rating,
                availabilityWindows.stream().map(AvailabilityWindowDTO::toDomain).collect(Collectors.toSet()));
    }
}
