package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

@Component
public class ServiceTypeFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return criteria.serviceType() == null || maid.offers(criteria.serviceType());
    }

    @Override
    public int order() {
        return 10;
    }
}
