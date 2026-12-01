package com.rupeek.maid.service.discovery;

import com.rupeek.maid.domain.maid.Maid;

import java.util.Comparator;

public enum MaidSort {
    RATING_DESC(Comparator.comparingDouble(Maid::rating).reversed()),
    PRICE_ASC(Comparator.comparing(Maid::hourlyRate)),
    PRICE_DESC(Comparator.comparing(Maid::hourlyRate).reversed());

    private final Comparator<Maid> comparator;

    MaidSort(Comparator<Maid> comparator) {
        this.comparator = comparator;
    }

    public Comparator<Maid> comparator() {
        return comparator;
    }
}
