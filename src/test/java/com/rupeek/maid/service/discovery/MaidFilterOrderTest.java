package com.rupeek.maid.service.discovery;

import com.rupeek.maid.service.discovery.filter.AvailabilityFilter;
import com.rupeek.maid.service.discovery.filter.GenderPreferenceFilter;
import com.rupeek.maid.service.discovery.filter.PriceFilter;
import com.rupeek.maid.service.discovery.filter.RatingFilter;
import com.rupeek.maid.service.discovery.filter.ServiceTypeFilter;
import com.rupeek.maid.service.discovery.filter.SkillsFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the ordering contract {@link MaidSearchService} relies on: cheap, highly selective
 * checks first, the availability scan last.
 */
class MaidFilterOrderTest {

    private final List<MaidFilter> filters = List.of(
            new AvailabilityFilter(),
            new GenderPreferenceFilter(),
            new ServiceTypeFilter(),
            new PriceFilter(),
            new SkillsFilter(),
            new RatingFilter());

    @Test
    @DisplayName("sorting by order() runs the cheap checks first and availability last")
    void ordersCheapFiltersFirst() {
        List<Class<?>> sorted = filters.stream()
                .sorted(Comparator.comparingInt(MaidFilter::order))
                .map(Object::getClass)
                .toList();

        assertThat(sorted).containsExactly(
                ServiceTypeFilter.class,
                SkillsFilter.class,
                RatingFilter.class,
                PriceFilter.class,
                GenderPreferenceFilter.class,
                AvailabilityFilter.class);
    }

    @Test
    @DisplayName("no two filters claim the same order, so the sort is deterministic")
    void ordersAreDistinct() {
        List<Integer> orders = filters.stream().map(MaidFilter::order).toList();

        assertThat(orders).doesNotHaveDuplicates();
    }
}
