package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CardPaymentGatewayTest {

    private final CardPaymentGateway gateway = new CardPaymentGateway();

    private ChargeRequest charge(Money amount) {
        return new ChargeRequest("bkg-1#1", "cust-1", amount);
    }

    @Test
    @DisplayName("serves card payments")
    void servesCard() {
        assertThat(gateway.method()).isEqualTo(PaymentMethod.CARD);
    }

    @Test
    @DisplayName("an ordinary amount is captured and gets a card reference")
    void capturesOrdinaryAmount() {
        GatewayResponse response = gateway.charge(charge(Money.of(400)));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).startsWith("card_");
        assertThat(response.failureReason()).isNull();
    }

    @Test
    @DisplayName("the per-transaction limit is inclusive")
    void allowsExactlyTheLimit() {
        assertThat(gateway.charge(charge(Money.of(50_000))).success()).isTrue();
    }

    @Test
    @DisplayName("a rupee over the limit is declined, with a reason")
    void declinesOverTheLimit() {
        GatewayResponse response = gateway.charge(charge(Money.of("50000.01")));

        assertThat(response.success()).isFalse();
        assertThat(response.gatewayReference()).isNull();
        assertThat(response.failureReason()).contains("per-transaction card limit");
    }

    @Test
    @DisplayName("every charge gets its own reference")
    void referencesAreUnique() {
        String first = gateway.charge(charge(Money.of(400))).gatewayReference();
        String second = gateway.charge(charge(Money.of(400))).gatewayReference();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    @DisplayName("a refund points back at the original charge")
    void refundsAgainstTheOriginalCharge() {
        GatewayResponse response = gateway.refund("card_abc", Money.of(200));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).isEqualTo("card_rfnd_card_abc");
    }
}
