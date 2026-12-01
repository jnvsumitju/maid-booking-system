package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

@Component
public class PriceFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return criteria.maxHourlyRate() == null || !maid.hourlyRate().isGreaterThan(criteria.maxHourlyRate());
    }

    @Override
    public int order() {
        return 40;
    }
}
