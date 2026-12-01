package com.rupeek.maid.service;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.SlotUnavailableException;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The inventory invariant under contention: a slot is sold at most once, and a request that
 * loses the race leaves nothing behind. Each scenario is replayed many times, because a lost
 * lock shows up as a rare interleaving rather than a reliable failure.
 */
class AvailabilityServiceConcurrencyTest {

    private static final int THREADS = 8;
    private static final int ROUNDS = 60;

    private record Fixture(MaidRepository repository, AvailabilityService service) {

        static Fixture withMaids(String... maidIds) {
            MaidRepository repository = new InMemoryMaidRepository();
            for (String maidId : maidIds) {
                repository.save(aMaid().withId(maidId).build());
            }
            return new Fixture(repository, new AvailabilityService(repository));
        }

        Set<TimeSlot> bookedSlotsOf(String maidId) {
            return repository.findById(maidId).orElseThrow().bookedSlots();
        }
    }

    /** Fires every request at once and returns which of them were accepted. */
    private List<Boolean> race(AvailabilityService service, List<String> maidIds, List<List<TimeSlot>> requests)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(requests.size());
        try {
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>(requests.size());
            for (int i = 0; i < requests.size(); i++) {
                String maidId = maidIds.get(i);
                List<TimeSlot> slots = requests.get(i);
                futures.add(pool.submit(() -> {
                    startGate.await();
                    try {
                        service.reserveAll(maidId, slots);
                        return true;
                    } catch (SlotUnavailableException declined) {
                        return false;
                    }
                }));
            }
            startGate.countDown();

            List<Boolean> accepted = new ArrayList<>(requests.size());
            for (Future<Boolean> future : futures) {
                accepted.add(future.get(10, TimeUnit.SECONDS));
            }
            return accepted;
        } finally {
            pool.shutdownNow();
        }
    }

    private List<String> repeat(String maidId, int times) {
        return java.util.Collections.nCopies(times, maidId);
    }

    @Test
    @Timeout(60)
    @DisplayName("eight threads chasing one slot: exactly one gets it, every other is declined")
    void onlyOneThreadWinsTheSameSlot() throws Exception {
        TimeSlot contested = onMonday(10, 12);

        for (int round = 0; round < ROUNDS; round++) {
            Fixture fixture = Fixture.withMaids("maid-1");

            List<Boolean> accepted = race(fixture.service(), repeat("maid-1", THREADS),
                    java.util.Collections.nCopies(THREADS, List.of(contested)));

            assertThat(accepted).as("round %d: accepted reservations", round)
                    .containsOnlyOnce(true);
            assertThat(fixture.bookedSlotsOf("maid-1")).as("round %d: booked slots", round)
                    .containsExactly(contested);
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("a multi-slot request that loses the race holds nothing at all")
    void losingRequestLeavesNoPartialHold() throws Exception {
        List<TimeSlot> first = List.of(onMonday(10, 12), onMonday(14, 16));
        List<TimeSlot> second = List.of(onMonday(14, 16), onMonday(16, 18));

        for (int round = 0; round < ROUNDS; round++) {
            Fixture fixture = Fixture.withMaids("maid-1");

            List<Boolean> accepted = race(fixture.service(), repeat("maid-1", 2), List.of(first, second));

            // 14:00-16:00 is in both requests, so exactly one of them can be served
            assertThat(accepted).as("round %d: accepted reservations", round).containsOnlyOnce(true);

            Set<TimeSlot> booked = fixture.bookedSlotsOf("maid-1");
            assertThat(booked).as("round %d: the winner's slots and nothing else", round)
                    .hasSize(2)
                    .isSubsetOf(accepted.getFirst() ? first : second);
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("different maids are independent: every distinct slot is accepted")
    void distinctSlotsAcrossMaidsAllSucceed() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Fixture fixture = Fixture.withMaids("maid-1", "maid-2");

            List<String> maidIds = new ArrayList<>();
            List<List<TimeSlot>> requests = new ArrayList<>();
            for (String maidId : List.of("maid-1", "maid-2")) {
                for (int hour = 9; hour < 13; hour++) {
                    maidIds.add(maidId);
                    requests.add(List.of(onMonday(hour, hour + 1)));
                }
            }

            List<Boolean> accepted = race(fixture.service(), maidIds, requests);

            assertThat(accepted).as("round %d", round).containsOnly(true);
            assertThat(fixture.bookedSlotsOf("maid-1")).hasSize(4);
            assertThat(fixture.bookedSlotsOf("maid-2")).hasSize(4);
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("releasing while others are reserving never double-sells the slot")
    void releaseDoesNotOpenADoubleSale() throws Exception {
        TimeSlot contested = onMonday(10, 12);

        for (int round = 0; round < ROUNDS; round++) {
            Fixture fixture = Fixture.withMaids("maid-1");
            AvailabilityService service = fixture.service();
            service.reserveAll("maid-1", List.of(contested));

            ExecutorService pool = Executors.newFixedThreadPool(THREADS);
            try {
                CountDownLatch startGate = new CountDownLatch(1);
                List<Future<Boolean>> futures = new ArrayList<>();
                // one releaser, the rest trying to grab the slot the moment it frees up
                futures.add(pool.submit(() -> {
                    startGate.await();
                    service.releaseAll("maid-1", List.of(contested));
                    return false;
                }));
                for (int i = 1; i < THREADS; i++) {
                    futures.add(pool.submit(() -> {
                        startGate.await();
                        try {
                            service.reserveAll("maid-1", List.of(contested));
                            return true;
                        } catch (SlotUnavailableException declined) {
                            return false;
                        }
                    }));
                }
                startGate.countDown();

                int accepted = 0;
                for (Future<Boolean> future : futures) {
                    if (future.get(10, TimeUnit.SECONDS)) {
                        accepted++;
                    }
                }

                assertThat(accepted).as("round %d: at most one reservation after the release", round)
                        .isLessThanOrEqualTo(1);
                assertThat(fixture.bookedSlotsOf("maid-1")).as("round %d", round)
                        .hasSizeLessThanOrEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
