package com.rupeek.maid.service;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.exception.SlotUnavailableException;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.TUESDAY;
import static com.rupeek.maid.testsupport.Slots.on;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The maid under test works Mondays 09:00-18:00. */
class AvailabilityServiceTest {

    private MaidRepository maidRepository;
    private AvailabilityService availabilityService;

    @BeforeEach
    void setUp() {
        maidRepository = new InMemoryMaidRepository();
        maidRepository.save(aMaid().withId("maid-1").build());
        availabilityService = new AvailabilityService(maidRepository);
    }

    @Test
    @DisplayName("a free slot inside her working hours is available")
    void freeSlotIsAvailable() {
        assertThat(availabilityService.isAvailable("maid-1", onMonday(10, 12))).isTrue();
    }

    @Test
    @DisplayName("a slot outside her working hours is not available")
    void slotOutsideWorkingHoursIsNotAvailable() {
        assertThat(availabilityService.isAvailable("maid-1", on(TUESDAY, 10, 12))).isFalse();
        assertThat(availabilityService.isAvailable("maid-1", onMonday(19, 20))).isFalse();
    }

    @Test
    @DisplayName("reserving holds every slot in the request")
    void reservesEverySlot() {
        availabilityService.reserveAll("maid-1", List.of(onMonday(10, 12), onMonday(14, 16)));

        assertThat(availabilityService.isAvailable("maid-1", onMonday(10, 12))).isFalse();
        assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isFalse();
        assertThat(maidRepository.findById("maid-1").orElseThrow().bookedSlots())
                .containsExactlyInAnyOrder(onMonday(10, 12), onMonday(14, 16));
    }

    @Test
    @DisplayName("back-to-back slots both fit")
    void backToBackSlotsBothFit() {
        availabilityService.reserveAll("maid-1", List.of(onMonday(10, 12), onMonday(12, 14)));

        assertThat(maidRepository.findById("maid-1").orElseThrow().bookedSlots()).hasSize(2);
    }

    @Test
    @DisplayName("a taken slot cannot be held twice")
    void rejectsAlreadyTakenSlot() {
        availabilityService.reserveAll("maid-1", List.of(onMonday(10, 12)));

        assertThatThrownBy(() -> availabilityService.reserveAll("maid-1", List.of(onMonday(11, 13))))
                .isInstanceOf(SlotUnavailableException.class)
                .hasMessageContaining("maid-1");
    }

    @Test
    @DisplayName("a slot outside working hours cannot be held")
    void rejectsSlotOutsideWorkingHours() {
        assertThatThrownBy(() -> availabilityService.reserveAll("maid-1", List.of(on(TUESDAY, 10, 12))))
                .isInstanceOf(SlotUnavailableException.class);
    }

    @Test
    @DisplayName("reserving is all or nothing: a later clash releases the slots already held")
    void rollsBackWhenOneSlotClashes() {
        availabilityService.reserveAll("maid-1", List.of(onMonday(14, 16)));

        List<TimeSlot> request = List.of(onMonday(10, 12), onMonday(14, 16));

        assertThatThrownBy(() -> availabilityService.reserveAll("maid-1", request))
                .isInstanceOf(SlotUnavailableException.class);

        // the first slot must not stay held by the failed attempt
        assertThat(availabilityService.isAvailable("maid-1", onMonday(10, 12))).isTrue();
        assertThat(maidRepository.findById("maid-1").orElseThrow().bookedSlots())
                .containsExactly(onMonday(14, 16));
    }

    @Test
    @DisplayName("a request that overlaps itself is rejected before anything is held")
    void rejectsSelfOverlappingRequest() {
        List<TimeSlot> overlapping = List.of(onMonday(10, 12), onMonday(11, 13));

        assertThatThrownBy(() -> availabilityService.reserveAll("maid-1", overlapping))
                .isInstanceOf(SlotUnavailableException.class);

        assertThat(maidRepository.findById("maid-1").orElseThrow().bookedSlots()).isEmpty();
    }

    @Test
    @DisplayName("releasing puts the slots back on the market")
    void releasesSlots() {
        availabilityService.reserveAll("maid-1", List.of(onMonday(10, 12), onMonday(14, 16)));

        availabilityService.releaseAll("maid-1", List.of(onMonday(10, 12)));

        assertThat(availabilityService.isAvailable("maid-1", onMonday(10, 12))).isTrue();
        assertThat(availabilityService.isAvailable("maid-1", onMonday(14, 16))).isFalse();
    }

    @Test
    @DisplayName("releasing a slot that was never held changes nothing")
    void releasingAnUnheldSlotIsANoOp() {
        availabilityService.releaseAll("maid-1", List.of(onMonday(10, 12)));

        assertThat(maidRepository.findById("maid-1").orElseThrow().bookedSlots()).isEmpty();
    }

    @Test
    @DisplayName("an unknown maid is reported as not found")
    void unknownMaid() {
        assertThatThrownBy(() -> availabilityService.isAvailable("ghost", onMonday(10, 12)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("ghost");

        assertThatThrownBy(() -> availabilityService.reserveAll("ghost", List.of(onMonday(10, 12))))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> availabilityService.releaseAll("ghost", List.of(onMonday(10, 12))))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
