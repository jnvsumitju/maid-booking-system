package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class SkillsFilterTest {

    private final SkillsFilter filter = new SkillsFilter();

    @Test
    @DisplayName("passes every maid when no skills are required")
    void noRequiredSkillsMatchesEveryone() {
        Maid maid = aMaid().offering(ServiceType.CLEANING).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Test
    @DisplayName("null required skills is treated as 'none required', not as a mismatch")
    void nullRequiredSkillsIsNormalisedToEmpty() {
        Maid maid = aMaid().offering(ServiceType.CLEANING).build();

        SearchCriteria criteria = SearchCriteria.builder().requiredSkills(null).build();

        assertThat(criteria.requiredSkills()).isEmpty();
        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("keeps a maid offering strictly more than what was asked for")
    void keepsMaidOfferingASuperset() {
        Maid maid = aMaid().offering(ServiceType.CLEANING, ServiceType.COOKING, ServiceType.LAUNDRY).build();

        SearchCriteria criteria = SearchCriteria.builder()
                .requiredSkills(Set.of(ServiceType.CLEANING, ServiceType.LAUNDRY))
                .build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("every requested skill must be offered, not just one of them")
    void dropsMaidMissingASingleRequestedSkill() {
        Maid maid = aMaid().offering(ServiceType.CLEANING, ServiceType.COOKING).build();

        SearchCriteria criteria = SearchCriteria.builder()
                .requiredSkills(Set.of(ServiceType.CLEANING, ServiceType.DISHWASHING))
                .build();

        assertThat(filter.matches(maid, criteria)).isFalse();
    }
}
