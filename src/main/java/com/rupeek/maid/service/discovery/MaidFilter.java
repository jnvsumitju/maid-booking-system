package com.rupeek.maid.service.discovery;

import com.rupeek.maid.domain.maid.Maid;

/**
 * One search predicate (specification pattern). A new filter is a new {@code @Component}
 * implementing this interface — Spring injects it into {@link MaidSearchService} and nothing
 * else changes.
 *
 * <p>Contract: when the criterion a filter cares about is absent, it must return {@code true}.
 */
public interface MaidFilter {

    boolean matches(Maid maid, SearchCriteria criteria);

    /** Lower runs first; put cheap, highly selective filters before expensive ones. */
    default int order() {
        return 100;
    }
}
