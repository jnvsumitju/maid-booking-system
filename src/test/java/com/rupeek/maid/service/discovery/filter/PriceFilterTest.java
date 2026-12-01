package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class PriceFilterTest {

    private final PriceFilter filter = new PriceFilter();

    @Test
    @DisplayName("passes every maid when no budget is given")
    void absentCriterionMatchesEveryone() {
        Maid maid = aMaid().withHourlyRate(5_000).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Test
    @DisplayName("budget is inclusive: a maid priced exactly at the cap is kept")
    void keepsMaidExactlyAtTheCap() {
        Maid maid = aMaid().withHourlyRate(200).build();

        SearchCriteria criteria = SearchCriteria.builder().maxHourlyRate(Money.of(200)).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("scale does not change the comparison: 200 equals 200.00")
    void comparesByValueNotScale() {
        Maid maid = aMaid().withHourlyRate("200.00").build();

        SearchCriteria criteria = SearchCriteria.builder().maxHourlyRate(Money.of(200)).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("keeps a maid cheaper than the cap")
    void keepsCheaperMaid() {
        Maid maid = aMaid().withHourlyRate(150).build();

        SearchCriteria criteria = SearchCriteria.builder().maxHourlyRate(Money.of(200)).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("drops a maid even a rupee over the cap")
    void dropsMaidOverTheCap() {
        Maid maid = aMaid().withHourlyRate("200.01").build();

        SearchCriteria criteria = SearchCriteria.builder().maxHourlyRate(Money.of(200)).build();

        assertThat(filter.matches(maid, criteria)).isFalse();
    }
}
