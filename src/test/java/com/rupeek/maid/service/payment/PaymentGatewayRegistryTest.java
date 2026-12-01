package com.rupeek.maid.service.payment;

import com.rupeek.maid.domain.exception.InvalidRequestException;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.testsupport.RecordingGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentGatewayRegistryTest {

    @Test
    @DisplayName("resolves each payment method to its own gateway")
    void resolvesEachMethod() {
        PaymentGateway card = RecordingGateway.forMethod(PaymentMethod.CARD);
        PaymentGateway upi = RecordingGateway.forMethod(PaymentMethod.UPI);

        PaymentGatewayRegistry registry = new PaymentGatewayRegistry(List.of(card, upi));

        assertThat(registry.gatewayFor(PaymentMethod.CARD)).isSameAs(card);
        assertThat(registry.gatewayFor(PaymentMethod.UPI)).isSameAs(upi);
    }

    @Test
    @DisplayName("a method nobody handles is a bad request")
    void rejectsUnsupportedMethod() {
        PaymentGatewayRegistry registry =
                new PaymentGatewayRegistry(List.of(RecordingGateway.forMethod(PaymentMethod.CARD)));

        assertThatThrownBy(() -> registry.gatewayFor(PaymentMethod.WALLET))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unsupported payment method: WALLET");
    }

    @Test
    @DisplayName("two gateways for one method fail fast at startup")
    void rejectsDuplicateGateways() {
        List<PaymentGateway> duplicates = List.of(
                RecordingGateway.forMethod(PaymentMethod.UPI),
                RecordingGateway.forMethod(PaymentMethod.UPI));

        assertThatThrownBy(() -> new PaymentGatewayRegistry(duplicates))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Two gateways registered for UPI");
    }
}
