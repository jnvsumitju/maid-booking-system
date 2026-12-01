package com.rupeek.maid.api;

import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.repository.InMemoryMaidRepository;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.MaidService;
import com.rupeek.maid.service.discovery.MaidFilter;
import com.rupeek.maid.service.discovery.MaidSearchService;
import com.rupeek.maid.service.discovery.filter.AvailabilityFilter;
import com.rupeek.maid.service.discovery.filter.GenderPreferenceFilter;
import com.rupeek.maid.service.discovery.filter.PriceFilter;
import com.rupeek.maid.service.discovery.filter.RatingFilter;
import com.rupeek.maid.service.discovery.filter.ServiceTypeFilter;
import com.rupeek.maid.service.discovery.filter.SkillsFilter;
import com.rupeek.maid.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static com.rupeek.maid.testsupport.MaidBuilder.aMaid;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The real services behind the controller, with the production advice attached. */
class MaidControllerTest {

    private static final List<MaidFilter> FILTERS = List.of(
            new ServiceTypeFilter(), new SkillsFilter(), new RatingFilter(),
            new PriceFilter(), new GenderPreferenceFilter(), new AvailabilityFilter());

    private final MaidRepository maidRepository = new InMemoryMaidRepository();

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MaidController(
                    new MaidService(maidRepository, new SequentialIdGenerator()),
                    new MaidSearchService(maidRepository, FILTERS)))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    private static final String ONBOARD_BODY = """
            {
              "name": "Asha",
              "gender": "FEMALE",
              "locality": "Koramangala",
              "services": ["CLEANING", "COOKING"],
              "hourlyRate": 250,
              "rating": 4.5,
              "availabilityWindows": [{"day": "MONDAY", "from": "09:00:00", "to": "18:00:00"}]
            }
            """;

    @Nested
    @DisplayName("onboarding")
    class Onboarding {

        @Test
        @DisplayName("a valid maid is created with a generated id")
        void onboardsAMaid() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON).content(ONBOARD_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value("maid-1"))
                    .andExpect(jsonPath("$.name").value("Asha"))
                    .andExpect(jsonPath("$.gender").value("FEMALE"))
                    .andExpect(jsonPath("$.locality").value("koramangala"))
                    .andExpect(jsonPath("$.services").value(org.hamcrest.Matchers.containsInAnyOrder(
                            "CLEANING", "COOKING")))
                    .andExpect(jsonPath("$.hourlyRate").value(250.00))
                    .andExpect(jsonPath("$.rating").value(4.5))
                    .andExpect(jsonPath("$.availabilityWindows[0].day").value("MONDAY"))
                    .andExpect(jsonPath("$.bookedSlots").isEmpty());
        }

        @Test
        @DisplayName("the onboarded maid can be fetched back")
        void onboardedMaidIsStored() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON).content(ONBOARD_BODY));

            mockMvc.perform(get("/api/v1/maids/maid-1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Asha"));
        }

        @Test
        @DisplayName("a blank name is a validation failure naming the field")
        void rejectsBlankName() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("\"Asha\"", "\"  \"")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("name")));
        }

        @Test
        @DisplayName("a maid must offer at least one service")
        void rejectsEmptyServices() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("[\"CLEANING\", \"COOKING\"]", "[]")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("services")));
        }

        @Test
        @DisplayName("an hourly rate below one rupee is rejected")
        void rejectsTooSmallRate() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("\"hourlyRate\": 250", "\"hourlyRate\": 0")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("hourlyRate")));
        }

        @Test
        @DisplayName("a rating outside 0..5 is rejected")
        void rejectsRatingOutOfRange() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("\"rating\": 4.5", "\"rating\": 9")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("rating")));
        }

        @Test
        @DisplayName("availability windows are validated too")
        void rejectsWindowWithoutADay() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("\"day\": \"MONDAY\", ", "")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        }

        @Test
        @DisplayName("a window whose end is not after its start is a bad request, not a 500")
        void rejectsInvertedWindow() throws Exception {
            mockMvc.perform(post("/api/v1/maids").contentType(MediaType.APPLICATION_JSON)
                            .content(ONBOARD_BODY.replace("\"to\": \"18:00:00\"", "\"to\": \"08:00:00\"")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("window end")));
        }
    }

    @Nested
    @DisplayName("fetching one maid")
    class Fetching {

        @Test
        @DisplayName("an unknown id is a 404")
        void unknownMaidIs404() throws Exception {
            mockMvc.perform(get("/api/v1/maids/ghost"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.message").value("Maid not found: ghost"));
        }
    }

    @Nested
    @DisplayName("search")
    class Search {

        private void seed() {
            maidRepository.save(aMaid().withId("cheap").withName("Chetan").withGender(Gender.MALE)
                    .withLocality("koramangala").offering(ServiceType.CLEANING, ServiceType.LAUNDRY)
                    .withHourlyRate(200).withRating(3.9).build());
            maidRepository.save(aMaid().withId("mid").withName("Asha").withGender(Gender.FEMALE)
                    .withLocality("koramangala").offering(ServiceType.CLEANING, ServiceType.COOKING)
                    .withHourlyRate(300).withRating(4.8).build());
            maidRepository.save(aMaid().withId("other-area").withName("Deepa").withGender(Gender.FEMALE)
                    .withLocality("indiranagar").offering(ServiceType.CLEANING)
                    .withHourlyRate(250).withRating(4.5).build());
        }

        @Test
        @DisplayName("no criteria returns everyone, best rated first")
        void searchesEveryone() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].id").value("mid"));
        }

        @Test
        @DisplayName("locality narrows the result")
        void filtersByLocality() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search").param("locality", "koramangala"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.containsInAnyOrder("mid", "cheap")));
        }

        @Test
        @DisplayName("every criterion is passed through to the search")
        void appliesEveryCriterion() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search")
                            .param("locality", "koramangala")
                            .param("serviceType", "COOKING")
                            .param("skills", "CLEANING", "COOKING")
                            .param("minRating", "4.5")
                            .param("maxHourlyRate", "350")
                            .param("gender", "FEMALE")
                            .param("startAt", "2026-12-07T10:00:00")
                            .param("durationMinutes", "120"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value("mid"));
        }

        @Test
        @DisplayName("sort=PRICE_ASC puts the cheapest first")
        void sortsByPrice() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search").param("locality", "koramangala")
                            .param("sort", "PRICE_ASC"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value("cheap"))
                    .andExpect(jsonPath("$[1].id").value("mid"));
        }

        @Test
        @DisplayName("a slot nobody can serve returns an empty list")
        void emptyWhenNobodyIsFree() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search")
                            .param("startAt", "2026-12-07T23:00:00")
                            .param("durationMinutes", "60"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("a start without a duration is ignored rather than failing")
        void ignoresHalfASlot() throws Exception {
            seed();

            mockMvc.perform(get("/api/v1/maids/search").param("startAt", "2026-12-07T23:00:00"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3));
        }

        @Test
        @DisplayName("an unknown enum value is a bad request")
        void rejectsUnknownServiceType() throws Exception {
            mockMvc.perform(get("/api/v1/maids/search").param("serviceType", "FLYING"))
                    .andExpect(status().isBadRequest());
        }
    }
}
