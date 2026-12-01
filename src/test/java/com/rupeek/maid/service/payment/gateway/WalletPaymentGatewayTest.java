package com.rupeek.maid.service.payment.gateway;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WalletPaymentGatewayTest {

    private final WalletPaymentGateway gateway = new WalletPaymentGateway();

    private ChargeRequest charge(Money amount) {
        return new ChargeRequest("bkg-1#1", "cust-1", amount);
    }

    @Test
    @DisplayName("serves wallet payments")
    void servesWallet() {
        assertThat(gateway.method()).isEqualTo(PaymentMethod.WALLET);
    }

    @Test
    @DisplayName("an unknown customer has an empty wallet")
    void unknownCustomerHasNoBalance() {
        assertThat(gateway.balanceOf("nobody")).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("credits add up")
    void creditsAccumulate() {
        gateway.credit("cust-1", Money.of(300));
        gateway.credit("cust-1", Money.of(200));

        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(500));
    }

    @Test
    @DisplayName("a charge within the balance is captured and debits the wallet")
    void capturesWithinBalance() {
        gateway.credit("cust-1", Money.of(1_000));

        GatewayResponse response = gateway.charge(charge(Money.of(400)));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).startsWith("wlt_");
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(600));
    }

    @Test
    @DisplayName("spending the exact balance is allowed and empties the wallet")
    void capturesTheExactBalance() {
        gateway.credit("cust-1", Money.of(400));

        assertThat(gateway.charge(charge(Money.of(400))).success()).isTrue();
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("too little balance declines the charge and leaves the wallet untouched")
    void declinesWhenBalanceIsShort() {
        gateway.credit("cust-1", Money.of(300));

        GatewayResponse response = gateway.charge(charge(Money.of(400)));

        assertThat(response.success()).isFalse();
        assertThat(response.failureReason()).contains("insufficient wallet balance");
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(300));
    }

    @Test
    @DisplayName("an empty wallet declines any charge")
    void declinesOnEmptyWallet() {
        assertThat(gateway.charge(charge(Money.of(1))).success()).isFalse();
    }

    @Test
    @DisplayName("a refund succeeds but does NOT yet credit the wallet back")
    void refundDoesNotCreditTheWalletBack() {
        gateway.credit("cust-1", Money.of(400));
        gateway.charge(charge(Money.of(400)));

        GatewayResponse response = gateway.refund("wlt_abc", Money.of(400));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).isEqualTo("wlt_rfnd_wlt_abc");
        // Current behaviour: the money is reported as refunded but the balance stays empty.
        // The class doc says refunds credit back to the wallet, so this is a known gap.
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.ZERO);
    }
}
