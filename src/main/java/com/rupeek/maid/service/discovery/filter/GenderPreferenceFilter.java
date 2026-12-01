package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

@Component
public class GenderPreferenceFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return criteria.preferredGender() == null || maid.gender() == criteria.preferredGender();
    }

    @Override
    public int order() {
        return 50;
    }
}
