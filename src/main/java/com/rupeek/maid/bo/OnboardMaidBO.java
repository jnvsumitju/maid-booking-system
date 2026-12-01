package com.rupeek.maid.bo;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.ServiceType;

import java.util.Set;

public record OnboardMaidBO(String name,
                                 Gender gender,
                                 String locality,
                                 Set<ServiceType> services,
                                 Money hourlyRate,
                                 double rating,
                                 Set<AvailabilityWindow> availabilityWindows) {
}
