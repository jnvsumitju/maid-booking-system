package com.rupeek.maid.api;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.service.payment.gateway.WalletPaymentGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The controller over a real in-memory wallet, with the production advice attached, so both the
 * happy path and the rejected amounts are exercised the way a client would see them.
 */
class WalletControllerTest {

    private final WalletPaymentGateway wallet = new WalletPaymentGateway();

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WalletController(wallet))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    @DisplayName("a top-up credits the wallet and answers with the new balance")
    void topsUpTheWallet() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "500"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"customerId\":\"cust-1\",\"balance\":500.00}"));

        assertThat(wallet.balanceOf("cust-1")).isEqualTo(Money.of(500));
    }

    @Test
    @DisplayName("top-ups accumulate")
    void topUpsAccumulate() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "500"));

        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "250.50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").exists())
                .andExpect(content().json("{\"customerId\":\"cust-1\",\"balance\":750.50}"));

        assertThat(wallet.balanceOf("cust-1")).isEqualTo(Money.of("750.50"));
    }

    @Test
    @DisplayName("each customer has their own wallet")
    void walletsArePerCustomer() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "500"));

        mockMvc.perform(get("/api/v1/wallet/cust-2"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"customerId\":\"cust-2\",\"balance\":0.00}"));
    }

    @Test
    @DisplayName("reading an untouched wallet gives zero, not a 404")
    void unknownCustomerHasZeroBalance() throws Exception {
        mockMvc.perform(get("/api/v1/wallet/nobody"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"customerId\":\"nobody\",\"balance\":0.00}"));
    }

    @Test
    @DisplayName("the balance endpoint reflects earlier top-ups")
    void readsBackTheBalance() throws Exception {
        wallet.credit("cust-1", Money.of(400));

        mockMvc.perform(get("/api/v1/wallet/cust-1"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"customerId\":\"cust-1\",\"balance\":400.00}"));
    }

    @Test
    @DisplayName("a negative top-up is rejected as a bad request and changes nothing")
    void rejectsNegativeAmount() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "-100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("negative")));

        assertThat(wallet.balanceOf("cust-1")).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("a top-up without an amount is a bad request")
    void requiresAnAmount() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("an amount that is not a number is a bad request")
    void rejectsNonNumericAmount() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/cust-1/credits").param("amount", "abc"))
                .andExpect(status().isBadRequest());

        assertThat(wallet.balanceOf("cust-1")).isEqualTo(Money.ZERO);
    }
}
