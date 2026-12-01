package com.rupeek.maid.domain.maid;

import com.rupeek.maid.domain.TimeSlot;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

public class MaidAvailability {
    private final Set<AvailabilityWindow> windows = new LinkedHashSet<>();
    private final Set<TimeSlot> bookedSlots = new CopyOnWriteArraySet<>();

    public MaidAvailability(Set<AvailabilityWindow> windows) {

        if (windows == null || windows.isEmpty()) {
            throw new IllegalArgumentException("a maid must declare at least one availability window");
        }

        this.windows.addAll(windows);
    }

    /**
     * Does the slot fall inside a declared working window?
     */
    public boolean isWithinWorkingHours(TimeSlot slot) {
        return windows.stream().anyMatch(w -> w.covers(slot));
    }

    /**
     * Is the slot free of already-sold work?
     */
    public boolean isFree(TimeSlot slot) {
        return bookedSlots.stream().noneMatch(booked -> booked.overlaps(slot));
    }

    public boolean canServe(TimeSlot slot) {
        return isWithinWorkingHours(slot) && isFree(slot);
    }

    /**
     * @return true if the slot was taken, false if it could not be served.
     */
    public boolean reserve(TimeSlot slot) {
        if (!canServe(slot)) {
            return false;
        }
        bookedSlots.add(slot);
        return true;
    }

    public void release(TimeSlot slot) {
        bookedSlots.remove(slot);
    }

    public Set<AvailabilityWindow> windows() {
        return Collections.unmodifiableSet(windows);
    }

    public Set<TimeSlot> bookedSlots() {
        return Collections.unmodifiableSet(bookedSlots);
    }
}
