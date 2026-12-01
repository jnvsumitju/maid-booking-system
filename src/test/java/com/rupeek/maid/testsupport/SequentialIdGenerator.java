package com.rupeek.maid.testsupport;

import com.rupeek.maid.utils.IdGenerator;

import java.util.concurrent.atomic.AtomicInteger;

/** Predictable ids, so tests can assert on them: {@code bkg-1}, {@code bkg-2}, ... */
public final class SequentialIdGenerator implements IdGenerator {

    private final AtomicInteger counter = new AtomicInteger();

    @Override
    public String newId(String prefix) {
        return prefix + "-" + counter.incrementAndGet();
    }
}
