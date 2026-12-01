package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class GenderPreferenceFilterTest {

    private final GenderPreferenceFilter filter = new GenderPreferenceFilter();

    @Test
    @DisplayName("no stated preference keeps maids of every gender")
    void absentCriterionMatchesEveryone() {
        Maid maid = aMaid().withGender(Gender.MALE).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Test
    @DisplayName("keeps a maid matching the stated preference")
    void keepsPreferredGender() {
        Maid maid = aMaid().withGender(Gender.FEMALE).build();

        SearchCriteria criteria = SearchCriteria.builder().preferredGender(Gender.FEMALE).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("drops a maid of a different gender than preferred")
    void dropsOtherGender() {
        Maid maid = aMaid().withGender(Gender.MALE).build();

        SearchCriteria criteria = SearchCriteria.builder().preferredGender(Gender.FEMALE).build();

        assertThat(filter.matches(maid, criteria)).isFalse();
    }
}
