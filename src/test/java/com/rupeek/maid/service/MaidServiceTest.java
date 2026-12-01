package com.rupeek.maid.service;

import com.rupeek.maid.bo.OnboardMaidBO;
import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.AvailabilityWindow;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import static com.rupeek.maid.testsupport.MaidBuilder.MONDAY_NINE_TO_SIX;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Onboarding is thin on purpose: it mints an id, hands everything else to the aggregate and
 * persists. These tests cover the mapping, the id, and that an invalid request stores nothing.
 */
class MaidServiceTest {

    private static final AvailabilityWindow TUESDAY_AFTERNOON =
            new AvailabilityWindow(DayOfWeek.TUESDAY, LocalTime.of(14, 0), LocalTime.of(20, 0));

    private MaidRepository maidRepository;
    private MaidService maidService;

    @BeforeEach
    void setUp() {
        maidRepository = new InMemoryMaidRepository();
        maidService = new MaidService(maidRepository, new SequentialIdGenerator());
    }

    private OnboardMaidBO request() {
        return new OnboardMaidBO("Asha", Gender.FEMALE, "koramangala",
                EnumSet.of(ServiceType.CLEANING, ServiceType.COOKING), Money.of(250), 4.5,
                new LinkedHashSet<>(Set.of(MONDAY_NINE_TO_SIX)));
    }

    private OnboardMaidBO withName(String name) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(name, base.gender(), base.locality(), base.services(),
                base.hourlyRate(), base.rating(), base.availabilityWindows());
    }

    private OnboardMaidBO withLocality(String locality) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(base.name(), base.gender(), locality, base.services(),
                base.hourlyRate(), base.rating(), base.availabilityWindows());
    }

    private OnboardMaidBO withServices(Set<ServiceType> services) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(base.name(), base.gender(), base.locality(), services,
                base.hourlyRate(), base.rating(), base.availabilityWindows());
    }

    private OnboardMaidBO withHourlyRate(Money hourlyRate) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(base.name(), base.gender(), base.locality(), base.services(),
                hourlyRate, base.rating(), base.availabilityWindows());
    }

    private OnboardMaidBO withRating(double rating) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(base.name(), base.gender(), base.locality(), base.services(),
                base.hourlyRate(), rating, base.availabilityWindows());
    }

    private OnboardMaidBO withWindows(Set<AvailabilityWindow> windows) {
        OnboardMaidBO base = request();
        return new OnboardMaidBO(base.name(), base.gender(), base.locality(), base.services(),
                base.hourlyRate(), base.rating(), windows);
    }

    @Nested
    @DisplayName("onboarding")
    class Onboarding {

        @Test
        @DisplayName("every field of the request lands on the maid")
        void mapsTheWholeRequest() {
            Maid maid = maidService.onboard(request());

            assertThat(maid.id()).isEqualTo("maid-1");
            assertThat(maid.name()).isEqualTo("Asha");
            assertThat(maid.gender()).isEqualTo(Gender.FEMALE);
            assertThat(maid.locality()).isEqualTo("koramangala");
            assertThat(maid.services()).containsExactlyInAnyOrder(ServiceType.CLEANING, ServiceType.COOKING);
            assertThat(maid.hourlyRate()).isEqualTo(Money.of(250));
            assertThat(maid.rating()).isEqualTo(4.5);
            assertThat(maid.workingWindows()).containsExactly(MONDAY_NINE_TO_SIX);
            assertThat(maid.bookedSlots()).isEmpty();
        }

        @Test
        @DisplayName("the maid is stored and can be read back")
        void persistsTheMaid() {
            Maid maid = maidService.onboard(request());

            assertThat(maidRepository.findById("maid-1")).contains(maid);
            assertThat(maidService.findById("maid-1")).isSameAs(maid);
        }

        @Test
        @DisplayName("ids come from the id generator, one per maid")
        void mintsAnIdPerMaid() {
            maidService.onboard(request());
            Maid second = maidService.onboard(withName("Bhavya"));

            assertThat(second.id()).isEqualTo("maid-2");
            assertThat(maidRepository.findAll()).extracting(Maid::id)
                    .containsExactlyInAnyOrder("maid-1", "maid-2");
        }

        @Test
        @DisplayName("several availability windows are all kept")
        void keepsEveryWindow() {
            Maid maid = maidService.onboard(withWindows(
                    new LinkedHashSet<>(Set.of(MONDAY_NINE_TO_SIX, TUESDAY_AFTERNOON))));

            assertThat(maid.workingWindows())
                    .containsExactlyInAnyOrder(MONDAY_NINE_TO_SIX, TUESDAY_AFTERNOON);
        }

        @Test
        @DisplayName("locality is normalised, so search by locality matches")
        void normalisesLocality() {
            Maid maid = maidService.onboard(withLocality("  Koramangala "));

            assertThat(maid.locality()).isEqualTo("koramangala");
            assertThat(maidRepository.findByLocality("koramangala")).containsExactly(maid);
        }

        @Test
        @DisplayName("the name is trimmed")
        void trimsTheName() {
            assertThat(maidService.onboard(withName("  Asha  ")).name()).isEqualTo("Asha");
        }

        @Test
        @DisplayName("the request's own collections are copied, not held onto")
        void copiesTheRequestsCollections() {
            Set<ServiceType> services = new HashSet<>(Set.of(ServiceType.CLEANING));
            Set<AvailabilityWindow> windows = new LinkedHashSet<>(Set.of(MONDAY_NINE_TO_SIX));
            OnboardMaidBO base = request();

            Maid maid = maidService.onboard(new OnboardMaidBO(base.name(), base.gender(), base.locality(),
                    services, base.hourlyRate(), base.rating(), windows));

            services.add(ServiceType.LAUNDRY);
            windows.add(TUESDAY_AFTERNOON);

            assertThat(maid.services()).containsExactly(ServiceType.CLEANING);
            assertThat(maid.workingWindows()).containsExactly(MONDAY_NINE_TO_SIX);
        }
    }

    @Nested
    @DisplayName("invalid requests are refused by the aggregate and stored nowhere")
    class InvalidRequests {

        @Test
        @DisplayName("a blank name")
        void blankName() {
            assertThatThrownBy(() -> maidService.onboard(withName("   ")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("name must not be blank");

            assertThat(maidRepository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("a blank locality")
        void blankLocality() {
            assertThatThrownBy(() -> maidService.onboard(withLocality("")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("locality must not be blank");

            assertThat(maidRepository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("no services at all")
        void noServices() {
            assertThatThrownBy(() -> maidService.onboard(withServices(Set.of())))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least one service");

            assertThat(maidRepository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("a free maid: an hourly rate of zero")
        void zeroHourlyRate() {
            assertThatThrownBy(() -> maidService.onboard(withHourlyRate(Money.ZERO)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("hourlyRate must be positive");

            assertThat(maidRepository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("a rating outside 0..5")
        void ratingOutOfRange() {
            assertThatThrownBy(() -> maidService.onboard(withRating(5.1)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("rating must be within [0,5]");

            assertThatThrownBy(() -> maidService.onboard(withRating(-0.1)))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThat(maidRepository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("no availability windows")
        void noWindows() {
            assertThatThrownBy(() -> maidService.onboard(withWindows(Set.of())))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least one availability window");

            assertThat(maidRepository.findAll()).isEmpty();
        }
    }

    @Nested
    @DisplayName("finding a maid")
    class Finding {

        @Test
        @DisplayName("an unknown id is a not-found, not an empty optional")
        void unknownId() {
            assertThatThrownBy(() -> maidService.findById("ghost"))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Maid not found: ghost");
        }
    }
}
