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
    @DisplayName("a refund credits the money back to the wallet it came out of")
    void refundCreditsTheWalletBack() {
        gateway.credit("cust-1", Money.of(400));
        String reference = gateway.charge(charge(Money.of(400))).gatewayReference();
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.ZERO);

        GatewayResponse response = gateway.refund(reference, Money.of(400));

        assertThat(response.success()).isTrue();
        assertThat(response.gatewayReference()).isEqualTo("wlt_rfnd_" + reference);
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("a part refund credits only that part")
    void partialRefundCreditsOnlyThatPart() {
        gateway.credit("cust-1", Money.of(1_000));
        String reference = gateway.charge(charge(Money.of(400))).gatewayReference();

        gateway.refund(reference, Money.of(150));

        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(750));
    }

    @Test
    @DisplayName("refunded money is spendable again")
    void refundedMoneyIsSpendableAgain() {
        gateway.credit("cust-1", Money.of(400));
        String reference = gateway.charge(charge(Money.of(400))).gatewayReference();
        gateway.refund(reference, Money.of(400));

        assertThat(gateway.charge(charge(Money.of(400))).success()).isTrue();
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("the refund goes to the customer who was charged, not to anyone else")
    void refundGoesToTheChargedCustomer() {
        gateway.credit("cust-1", Money.of(400));
        gateway.credit("cust-2", Money.of(400));
        String reference = gateway.charge(charge(Money.of(400))).gatewayReference();

        gateway.refund(reference, Money.of(400));

        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(400));
        assertThat(gateway.balanceOf("cust-2")).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("a reference this wallet never issued is declined, and credits nobody")
    void refundOfAnUnknownReferenceIsDeclined() {
        gateway.credit("cust-1", Money.of(400));

        GatewayResponse response = gateway.refund("wlt_never_issued", Money.of(400));

        assertThat(response.success()).isFalse();
        assertThat(response.failureReason()).contains("unknown wallet charge");
        assertThat(gateway.balanceOf("cust-1")).isEqualTo(Money.of(400));
    }

    @Test
    @DisplayName("a declined charge issues no reference to refund against")
    void declinedChargeLeavesNothingRefundable() {
        GatewayResponse declined = gateway.charge(charge(Money.of(400)));

        assertThat(declined.success()).isFalse();
        assertThat(declined.gatewayReference()).isNull();
        assertThat(gateway.refund("wlt_anything", Money.of(400)).success()).isFalse();
    }
}
