package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UpiPaymentGatewayTest {

    private final UpiPaymentGateway gateway = new UpiPaymentGateway();

    @Test
    @DisplayName("serves UPI payments")
    void servesUpi() {
        assertThat(gateway.method()).isEqualTo(PaymentMethod.UPI);
    }

    @Test
    @DisplayName("captures any amount, with a UPI reference")
    void capturesTheCharge() {
        GatewayResponse response = gateway.charge(new ChargeRequest("bkg-1#1", "cust-1", Money.of(400)));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).startsWith("upi_");
    }

    @Test
    @DisplayName("a refund points back at the original charge")
    void refundsAgainstTheOriginalCharge() {
        GatewayResponse response = gateway.refund("upi_abc", Money.of(200));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).isEqualTo("upi_rfnd_upi_abc");
    }
}
