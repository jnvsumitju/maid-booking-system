package com.rupeek.maid.service.discovery;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.discovery.filter.AvailabilityFilter;
import com.rupeek.maid.service.discovery.filter.GenderPreferenceFilter;
import com.rupeek.maid.service.discovery.filter.PriceFilter;
import com.rupeek.maid.service.discovery.filter.RatingFilter;
import com.rupeek.maid.service.discovery.filter.ServiceTypeFilter;
import com.rupeek.maid.service.discovery.filter.SkillsFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wires the real filters and the in-memory repository: the point of these tests is the
 * composition (locality narrowing, AND of every filter, sorting), not the individual predicates.
 */
class MaidSearchServiceTest {

    private static final List<MaidFilter> ALL_FILTERS = List.of(
            new ServiceTypeFilter(),
            new SkillsFilter(),
            new RatingFilter(),
            new PriceFilter(),
            new GenderPreferenceFilter(),
            new AvailabilityFilter());

    private MaidRepository repository;
    private MaidSearchService searchService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryMaidRepository();
        searchService = new MaidSearchService(repository, ALL_FILTERS);
    }

    private List<String> idsFor(SearchCriteria criteria) {
        return searchService.search(criteria).stream().map(Maid::id).toList();
    }

    @Nested
    @DisplayName("locality narrowing")
    class LocalityNarrowing {

        @Test
        @DisplayName("returns only maids in the requested locality")
        void narrowsToRequestedLocality() {
            repository.save(aMaid().withId("koramangala-1").withLocality("koramangala").build());
            repository.save(aMaid().withId("indiranagar-1").withLocality("indiranagar").build());

            assertThat(idsFor(SearchCriteria.builder().locality("koramangala").build()))
                    .containsExactly("koramangala-1");
        }

        @Test
        @DisplayName("locality matching ignores case and surrounding spaces")
        void localityIsNormalised() {
            repository.save(aMaid().withId("koramangala-1").withLocality("Koramangala").build());

            assertThat(idsFor(SearchCriteria.builder().locality("  KORAMANGALA ").build()))
                    .containsExactly("koramangala-1");
        }

        @Test
        @DisplayName("no locality searches every locality")
        void absentLocalitySearchesEverywhere() {
            repository.save(aMaid().withId("koramangala-1").withLocality("koramangala").build());
            repository.save(aMaid().withId("indiranagar-1").withLocality("indiranagar").build());

            assertThat(idsFor(SearchCriteria.builder().build()))
                    .containsExactlyInAnyOrder("koramangala-1", "indiranagar-1");
        }
    }

    @Nested
    @DisplayName("filter composition")
    class FilterComposition {

        @Test
        @DisplayName("a maid must satisfy every criterion, not just some")
        void appliesEveryFilter() {
            repository.save(aMaid().withId("match")
                    .offering(ServiceType.COOKING, ServiceType.CLEANING)
                    .withRating(4.6).withHourlyRate(200).withGender(Gender.FEMALE).build());
            repository.save(aMaid().withId("wrong-service")
                    .offering(ServiceType.LAUNDRY)
                    .withRating(4.6).withHourlyRate(200).withGender(Gender.FEMALE).build());
            repository.save(aMaid().withId("missing-skill")
                    .offering(ServiceType.COOKING)
                    .withRating(4.6).withHourlyRate(200).withGender(Gender.FEMALE).build());
            repository.save(aMaid().withId("rated-too-low")
                    .offering(ServiceType.COOKING, ServiceType.CLEANING)
                    .withRating(4.1).withHourlyRate(200).withGender(Gender.FEMALE).build());
            repository.save(aMaid().withId("too-expensive")
                    .offering(ServiceType.COOKING, ServiceType.CLEANING)
                    .withRating(4.6).withHourlyRate(400).withGender(Gender.FEMALE).build());
            repository.save(aMaid().withId("other-gender")
                    .offering(ServiceType.COOKING, ServiceType.CLEANING)
                    .withRating(4.6).withHourlyRate(200).withGender(Gender.MALE).build());
            repository.save(aMaid().withId("already-booked")
                    .offering(ServiceType.COOKING, ServiceType.CLEANING)
                    .withRating(4.6).withHourlyRate(200).withGender(Gender.FEMALE)
                    .alreadyBooked(onMonday(11, 13)).build());

            SearchCriteria criteria = SearchCriteria.builder()
                    .locality("koramangala")
                    .serviceType(ServiceType.COOKING)
                    .requiredSkills(Set.of(ServiceType.COOKING, ServiceType.CLEANING))
                    .minRating(4.5)
                    .maxHourlyRate(Money.of(250))
                    .preferredGender(Gender.FEMALE)
                    .slot(onMonday(10, 12))
                    .build();

            assertThat(idsFor(criteria)).containsExactly("match");
        }

        @Test
        @DisplayName("returns empty when nobody matches, rather than falling back to everyone")
        void returnsEmptyWhenNobodyMatches() {
            repository.save(aMaid().withId("cheap-but-unrated").withRating(2.0).build());

            SearchCriteria criteria = SearchCriteria.builder()
                    .locality("koramangala")
                    .minRating(4.5)
                    .build();

            assertThat(searchService.search(criteria)).isEmpty();
        }

        @Test
        @DisplayName("the order filters are injected in does not change the result")
        void resultIsIndependentOfInjectionOrder() {
            repository.save(aMaid().withId("match").withRating(4.8).build());
            repository.save(aMaid().withId("rated-too-low").withRating(3.0).build());

            SearchCriteria criteria = SearchCriteria.builder().locality("koramangala").minRating(4.5).build();

            MaidSearchService reversed = new MaidSearchService(repository, ALL_FILTERS.reversed());

            assertThat(reversed.search(criteria)).extracting(Maid::id)
                    .isEqualTo(idsFor(criteria))
                    .containsExactly("match");
        }
    }

    @Nested
    @DisplayName("sorting")
    class Sorting {

        @BeforeEach
        void threeMaids() {
            repository.save(aMaid().withId("cheap").withHourlyRate(150).withRating(4.0).build());
            repository.save(aMaid().withId("mid").withHourlyRate(200).withRating(4.9).build());
            repository.save(aMaid().withId("premium").withHourlyRate(300).withRating(4.5).build());
        }

        @Test
        @DisplayName("defaults to best rated first when no sort is given")
        void defaultsToRatingDesc() {
            SearchCriteria criteria = SearchCriteria.builder().locality("koramangala").build();

            assertThat(criteria.sort()).isEqualTo(MaidSort.RATING_DESC);
            assertThat(idsFor(criteria)).containsExactly("mid", "premium", "cheap");
        }

        @Test
        @DisplayName("sorts cheapest first")
        void sortsByPriceAscending() {
            SearchCriteria criteria = SearchCriteria.builder()
                    .locality("koramangala").sort(MaidSort.PRICE_ASC).build();

            assertThat(idsFor(criteria)).containsExactly("cheap", "mid", "premium");
        }

        @Test
        @DisplayName("sorts priciest first")
        void sortsByPriceDescending() {
            SearchCriteria criteria = SearchCriteria.builder()
                    .locality("koramangala").sort(MaidSort.PRICE_DESC).build();

            assertThat(idsFor(criteria)).containsExactly("premium", "mid", "cheap");
        }
    }
}
