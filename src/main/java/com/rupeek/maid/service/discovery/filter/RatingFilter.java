package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

@Component
public class RatingFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return criteria.minRating() == null || maid.rating() >= criteria.minRating();
    }

    @Override
    public int order() {
        return 30;
    }
}
