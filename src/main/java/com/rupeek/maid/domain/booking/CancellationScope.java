package com.rupeek.maid.domain.booking;

public enum CancellationScope {
    /** Cancel one occurrence of a recurring booking (or the only occurrence of a single one). */
    OCCURRENCE,
    /** Cancel every remaining occurrence. */
    SERIES
}
