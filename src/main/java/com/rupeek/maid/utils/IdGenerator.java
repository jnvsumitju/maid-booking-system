package com.rupeek.maid.utils;

/**
 * Identity generation behind an interface so tests can make ids deterministic.
 */
public interface IdGenerator {

    String newId(String prefix);
}
