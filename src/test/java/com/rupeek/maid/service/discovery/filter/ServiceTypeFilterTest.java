package com.rupeek.maid.service.discovery.filter;

import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.service.discovery.SearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class ServiceTypeFilterTest {

    private final ServiceTypeFilter filter = new ServiceTypeFilter();

    @Test
    @DisplayName("passes every maid when no service type is asked for")
    void absentCriterionMatchesEveryone() {
        Maid maid = aMaid().offering(ServiceType.CLEANING).build();

        assertThat(filter.matches(maid, SearchCriteria.builder().build())).isTrue();
    }

    @Test
    @DisplayName("keeps a maid who offers the requested service")
    void keepsMaidOfferingTheService() {
        Maid maid = aMaid().offering(ServiceType.CLEANING, ServiceType.COOKING).build();

        SearchCriteria criteria = SearchCriteria.builder().serviceType(ServiceType.COOKING).build();

        assertThat(filter.matches(maid, criteria)).isTrue();
    }

    @Test
    @DisplayName("drops a maid who does not offer the requested service")
    void dropsMaidNotOfferingTheService() {
        Maid maid = aMaid().offering(ServiceType.CLEANING).build();

        SearchCriteria criteria = SearchCriteria.builder().serviceType(ServiceType.LAUNDRY).build();

        assertThat(filter.matches(maid, criteria)).isFalse();
    }
}
