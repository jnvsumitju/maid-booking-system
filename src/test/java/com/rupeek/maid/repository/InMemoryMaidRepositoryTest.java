package com.rupeek.maid.repository;

import com.rupeek.maid.domain.maid.Maid;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.assertj.core.api.Assertions.assertThat;

class InMemoryMaidRepositoryTest {

    private final MaidRepository repository = new InMemoryMaidRepository();

    @Test
    @DisplayName("a saved maid is returned and can be found by id")
    void savesAndFindsById() {
        Maid maid = aMaid().withId("maid-1").build();

        assertThat(repository.save(maid)).isSameAs(maid);
        assertThat(repository.findById("maid-1")).contains(maid);
    }

    @Test
    @DisplayName("saving the same id again replaces the stored maid")
    void saveIsAnUpsert() {
        repository.save(aMaid().withId("maid-1").withName("Asha").build());
        repository.save(aMaid().withId("maid-1").withName("Bhavya").build());

        assertThat(repository.findAll()).hasSize(1);
        assertThat(repository.findById("maid-1")).map(Maid::name).contains("Bhavya");
    }

    @Test
    @DisplayName("an unknown id is empty, not null")
    void unknownIdIsEmpty() {
        assertThat(repository.findById("ghost")).isEmpty();
    }

    @Test
    @DisplayName("an empty repository has nothing to list")
    void findAllOnEmptyRepository() {
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("findAll lists every maid")
    void findsAll() {
        repository.save(aMaid().withId("maid-1").build());
        repository.save(aMaid().withId("maid-2").build());

        assertThat(repository.findAll()).extracting(Maid::id).containsExactlyInAnyOrder("maid-1", "maid-2");
    }

    @Test
    @DisplayName("the list findAll returns is a copy: changing it does not change the repository")
    void findAllReturnsACopy() {
        repository.save(aMaid().withId("maid-1").build());

        repository.findAll().clear();

        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    @DisplayName("locality lookup matches the maid's normalised locality")
    void findsByLocality() {
        Maid koramangala = repository.save(aMaid().withId("maid-1").withLocality("Koramangala").build());
        repository.save(aMaid().withId("maid-2").withLocality("indiranagar").build());

        assertThat(repository.findByLocality("koramangala")).containsExactly(koramangala);
    }

    @Test
    @DisplayName("the locality being searched for is trimmed and case-folded too")
    void localityLookupIsNormalised() {
        Maid maid = repository.save(aMaid().withId("maid-1").withLocality("koramangala").build());

        assertThat(repository.findByLocality("  KORAMANGALA ")).containsExactly(maid);
    }

    @Test
    @DisplayName("a locality nobody works in returns nothing")
    void unknownLocalityIsEmpty() {
        repository.save(aMaid().withId("maid-1").withLocality("koramangala").build());

        assertThat(repository.findByLocality("whitefield")).isEmpty();
    }

    @Test
    @DisplayName("no locality means every locality")
    void blankLocalityFallsBackToFindAll() {
        repository.save(aMaid().withId("maid-1").withLocality("koramangala").build());
        repository.save(aMaid().withId("maid-2").withLocality("indiranagar").build());

        assertThat(repository.findByLocality(null)).hasSize(2);
        assertThat(repository.findByLocality("")).hasSize(2);
        assertThat(repository.findByLocality("   ")).hasSize(2);
    }
}
