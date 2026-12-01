package com.rupeek.maid.domain.exception;

import com.rupeek.maid.domain.TimeSlot;

/**
 * Thrown when shared inventory (a maid's slot) is already taken or outside her working window.
 */
public class SlotUnavailableException extends DomainException {
    public SlotUnavailableException(String maidId, TimeSlot slot) {
        super("Maid " + maidId + " is not available for " + slot.start() + " - " + slot.end());
    }
}
