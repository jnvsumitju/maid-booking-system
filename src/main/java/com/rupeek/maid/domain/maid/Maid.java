package com.rupeek.maid.domain.maid;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public class Maid {
    private final String id;
    private final String name;
    private final Gender gender;
    private final String locality;
    private final Set<ServiceType> services;
    private final Money hourlyRate;
    private final MaidAvailability availability;
    private final double rating;

    public Maid(String id,
                String name,
                Gender gender,
                String locality,
                Set<ServiceType> services,
                Money hourlyRate,
                double rating,
                MaidAvailability availability) {
        this.id = requireText(id, "id");
        this.name = requireText(name, "name");
        this.gender = Objects.requireNonNull(gender, "gender");
        this.locality = requireText(locality, "locality").toLowerCase();
        if (services == null || services.isEmpty()) {
            throw new IllegalArgumentException("a maid must offer at least one service");
        }
        this.services = EnumSet.copyOf(services);
        this.hourlyRate = Objects.requireNonNull(hourlyRate, "hourlyRate");
        if (hourlyRate.isZero()) {
            throw new IllegalArgumentException("hourlyRate must be positive");
        }
        if (rating < 0 || rating > 5) {
            throw new IllegalArgumentException("rating must be within [0,5]: " + rating);
        }
        this.rating = rating;
        this.availability = Objects.requireNonNull(availability, "availability");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    public boolean offers(ServiceType service) {
        return services.contains(service);
    }

    /**
     * Can she take this slot, inside her working hours and not already sold?
     */
    public boolean canServe(TimeSlot slot) {
        return availability.canServe(slot);
    }

    /**
     * Holds a slot. Call this only through {@code AvailabilityService}: on its own this is a
     * check-and-set with no mutual exclusion.
     *
     * @return false if the slot cannot be served
     */
    public boolean reserve(TimeSlot slot) {
        return availability.reserve(slot);
    }

    /**
     * Puts a slot back on the market. Also goes through {@code AvailabilityService}.
     */
    public void release(TimeSlot slot) {
        availability.release(slot);
    }

    public Set<AvailabilityWindow> workingWindows() {
        return availability.windows();
    }

    public Set<TimeSlot> bookedSlots() {
        return availability.bookedSlots();
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Gender gender() {
        return gender;
    }

    public String locality() {
        return locality;
    }

    public Set<ServiceType> services() {
        return Collections.unmodifiableSet(services);
    }

    public Money hourlyRate() {
        return hourlyRate;
    }

    public double rating() {
        return rating;
    }
}
