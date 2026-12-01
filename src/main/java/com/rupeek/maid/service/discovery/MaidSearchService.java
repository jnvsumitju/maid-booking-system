package com.rupeek.maid.service.discovery;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.repository.MaidRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * Discovery. Knows nothing about individual criteria: it narrows by the repository's
 * cheap lookup, then asks every registered {@link MaidFilter} whether a maid matches.
 */
@Service
public class MaidSearchService {

    private final MaidRepository maidRepository;
    private final List<MaidFilter> filters;

    public MaidSearchService(MaidRepository maidRepository, List<MaidFilter> filters) {
        this.maidRepository = maidRepository;
        this.filters = filters.stream().sorted(Comparator.comparingInt(MaidFilter::order)).toList();
    }

    public List<Maid> search(SearchCriteria criteria) {
        return maidRepository.findByLocality(criteria.locality()).stream()
                .filter(maid -> filters.stream().allMatch(filter -> filter.matches(maid, criteria)))
                .sorted(criteria.sort().comparator())
                .toList();
    }
}
