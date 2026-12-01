package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

/**
 * Keeps only maids who can actually serve the requested slot: inside their working window and
 * not already booked. Runs last because it is the most expensive check.
 *
 * <p>Read without the inventory lock on purpose — search results are advisory, and the
 * authoritative check happens inside {@code AvailabilityService.reserveAll}.
 */
@Component
public class AvailabilityFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return criteria.slot() == null || maid.canServe(criteria.slot());
    }

    @Override
    public int order() {
        return 90;
    }
}
