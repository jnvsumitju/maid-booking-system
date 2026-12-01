package com.rupeek.maid.domain.booking;

public enum OccurrenceStatus {
    /** Slot is held, money not taken yet. */
    PENDING_PAYMENT,
    PAID,
    COMPLETED,
    CANCELLED;

    public boolean isActive() {
        return this == PENDING_PAYMENT || this == PAID;
    }

    public boolean canTransitionTo(OccurrenceStatus next) {
        return switch (this) {
            case PENDING_PAYMENT -> next == PAID || next == CANCELLED;
            case PAID -> next == COMPLETED || next == CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
    }
}
