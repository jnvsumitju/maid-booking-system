package com.rupeek.maid.testsupport;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.MaidAvailability;
import com.rupeek.maid.domain.maid.ServiceType;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Test data builder: every maid starts valid, each test overrides only the one attribute
 * its filter cares about.
 *
 * <p>Default maid works Mondays 09:00-18:00 and offers CLEANING only.
 */
public final class MaidBuilder {

    public static final AvailabilityWindow MONDAY_NINE_TO_SIX =
            new AvailabilityWindow(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(18, 0));

    private String id = "maid-1";
    private String name = "Asha";
    private Gender gender = Gender.FEMALE;
    private String locality = "koramangala";
    private Set<ServiceType> services = EnumSet.of(ServiceType.CLEANING);
    private Money hourlyRate = Money.of(200);
    private double rating = 4.5;
    private Set<AvailabilityWindow> windows = new LinkedHashSet<>(Set.of(MONDAY_NINE_TO_SIX));
    private final Set<TimeSlot> bookedSlots = new LinkedHashSet<>();

    private MaidBuilder() {
    }

    public static MaidBuilder aMaid() {
        return new MaidBuilder();
    }

    public MaidBuilder withId(String id) {
        this.id = id;
        return this;
    }

    public MaidBuilder withName(String name) {
        this.name = name;
        return this;
    }

    public MaidBuilder withGender(Gender gender) {
        this.gender = gender;
        return this;
    }

    public MaidBuilder withLocality(String locality) {
        this.locality = locality;
        return this;
    }

    public MaidBuilder offering(ServiceType... services) {
        this.services = EnumSet.copyOf(Arrays.asList(services));
        return this;
    }

    public MaidBuilder withHourlyRate(long hourlyRate) {
        this.hourlyRate = Money.of(hourlyRate);
        return this;
    }

    public MaidBuilder withHourlyRate(String hourlyRate) {
        this.hourlyRate = Money.of(hourlyRate);
        return this;
    }

    public MaidBuilder withRating(double rating) {
        this.rating = rating;
        return this;
    }

    public MaidBuilder working(AvailabilityWindow... windows) {
        this.windows = new LinkedHashSet<>(Arrays.asList(windows));
        return this;
    }

    /** Pre-books a slot, so the built maid looks like one already sold that time. */
    public MaidBuilder alreadyBooked(TimeSlot slot) {
        this.bookedSlots.add(slot);
        return this;
    }

    public Maid build() {
        Maid maid = new Maid(id, name, gender, locality, services, hourlyRate, rating,
                new MaidAvailability(windows));

        for (TimeSlot slot : bookedSlots) {
            if (!maid.reserve(slot)) {
                throw new IllegalStateException(
                        "fixture is inconsistent: " + slot + " is not reservable within " + windows);
            }
        }
        return maid;
    }
}
