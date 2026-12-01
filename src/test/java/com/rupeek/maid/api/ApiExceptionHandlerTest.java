package com.rupeek.maid.api;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.exception.InvalidStateTransitionException;
import com.rupeek.maid.domain.exception.PaymentFailedException;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.exception.SlotUnavailableException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Drives the advice through a throwaway controller, so the status and body for each failure
 * are asserted without standing up the real API.
 */
class ApiExceptionHandlerTest {

    record Payload(@NotBlank String customerId) {
    }

    @RestController
    @RequestMapping("/boom")
    static class ExplodingController {

        @org.springframework.web.bind.annotation.GetMapping("/not-found")
        String notFound() {
            throw new ResourceNotFoundException("Booking", "bkg-9");
        }

        @org.springframework.web.bind.annotation.GetMapping("/slot-taken")
        String slotTaken() {
            TimeSlot slot = onMonday(10, 12);
            throw new SlotUnavailableException("maid-1", slot);
        }

        @org.springframework.web.bind.annotation.GetMapping("/bad-state")
        String badState() {
            throw new InvalidStateTransitionException("Booking bkg-1 is already CANCELLED");
        }

        @org.springframework.web.bind.annotation.GetMapping("/payment-failed")
        String paymentFailed() {
            throw new PaymentFailedException("card declined");
        }

        @org.springframework.web.bind.annotation.GetMapping("/invalid-request")
        String invalidRequest() {
            throw new InvalidRequestException("occurrenceSequence is required");
        }

        @org.springframework.web.bind.annotation.GetMapping("/illegal-argument")
        String illegalArgument() {
            throw new IllegalArgumentException("rating must be within [0,5]: 9.0");
        }

        @PostMapping("/validated")
        String validated(@Valid @RequestBody Payload payload) {
            return payload.customerId();
        }
    }

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ExplodingController())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    @DisplayName("a missing resource is a 404")
    void notFoundIs404() throws Exception {
        mockMvc.perform(get("/boom/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Booking not found: bkg-9"));
    }

    @Test
    @DisplayName("a slot someone else already holds is a 409")
    void slotUnavailableIs409() throws Exception {
        mockMvc.perform(get("/boom/slot-taken"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("SLOT_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("maid-1")));
    }

    @Test
    @DisplayName("an illegal state change is a 409")
    void invalidStateIs409() throws Exception {
        mockMvc.perform(get("/boom/bad-state"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"))
                .andExpect(jsonPath("$.message").value("Booking bkg-1 is already CANCELLED"));
    }

    @Test
    @DisplayName("a declined payment is a 402")
    void paymentFailedIs402() throws Exception {
        mockMvc.perform(get("/boom/payment-failed"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.message").value("Payment failed: card declined"));
    }

    @Test
    @DisplayName("a bad request is a 400")
    void invalidRequestIs400() throws Exception {
        mockMvc.perform(get("/boom/invalid-request"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("occurrenceSequence is required"));
    }

    @Test
    @DisplayName("domain invariants that throw IllegalArgumentException are 400, not 500")
    void illegalArgumentIs400() throws Exception {
        mockMvc.perform(get("/boom/illegal-argument"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("rating must be within [0,5]: 9.0"));
    }

    @Test
    @DisplayName("bean validation failures name the offending field")
    void validationFailureNamesTheField() throws Exception {
        mockMvc.perform(post("/boom/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("customerId")));
    }
}
