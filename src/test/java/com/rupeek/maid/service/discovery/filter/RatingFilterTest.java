package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class RatingFilterTest {

    private final RatingFilter filter = new RatingFilter();

    @Test
    @DisplayName("passes every maid when no minimum rating is asked for")
    void absentCriterionMatchesEveryone() {
        Maid maid = aMaid().withRating(1.0).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Test
    @DisplayName("minimum rating is inclusive")
    void keepsMaidExactlyAtTheMinimum() {
        Maid maid = aMaid().withRating(4.0).build();

        SearchCriteria criteria = SearchCriteria.builder().minRating(4.0).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("keeps a maid rated above the minimum")
    void keepsMaidAboveTheMinimum() {
        Maid maid = aMaid().withRating(4.8).build();

        SearchCriteria criteria = SearchCriteria.builder().minRating(4.0).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("drops a maid rated below the minimum")
    void dropsMaidBelowTheMinimum() {
        Maid maid = aMaid().withRating(3.9).build();

        SearchCriteria criteria = SearchCriteria.builder().minRating(4.0).build();

        assertThat(filter.matches(maid, criteria)).isFalse();
    }
}
