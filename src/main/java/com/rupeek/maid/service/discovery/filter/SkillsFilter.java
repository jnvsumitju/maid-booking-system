package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.springframework.stereotype.Component;

/** Every requested skill must be offered by the maid. */
@Component
public class SkillsFilter implements MaidFilter {

    @Override
    public boolean matches(Maid maid, SearchCriteria criteria) {
        return maid.services().containsAll(criteria.requiredSkills());
    }

    @Override
    public int order() {
        return 20;
    }
}
