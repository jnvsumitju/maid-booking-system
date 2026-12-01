package com.rupeek.maid.testsupport;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.service.payment.ChargeRequest;
import com.rupeek.maid.service.payment.GatewayResponse;
import com.rupeek.maid.service.payment.PaymentGateway;

import java.util.ArrayList;
import java.util.List;

/**
 * A gateway that records what it was asked to do and answers however the test wants, so
 * payment tests can assert on the charge they sent and on how often it was sent.
 */
public final class RecordingGateway implements PaymentGateway {

    public record Refund(String gatewayReference, Money amount) {
    }

    private final PaymentMethod method;
    private final List<ChargeRequest> charges = new ArrayList<>();
    private final List<Refund> refunds = new ArrayList<>();
    private GatewayResponse chargeResponse = GatewayResponse.success("gw_charge_ref");
    private GatewayResponse refundResponse = GatewayResponse.success("gw_refund_ref");

    private RecordingGateway(PaymentMethod method) {
        this.method = method;
    }

    public static RecordingGateway forMethod(PaymentMethod method) {
        return new RecordingGateway(method);
    }

    public RecordingGateway decliningCharge(String reason) {
        this.chargeResponse = GatewayResponse.failure(reason);
        return this;
    }

    public RecordingGateway decliningRefund(String reason) {
        this.refundResponse = GatewayResponse.failure(reason);
        return this;
    }

    public RecordingGateway withChargeReference(String gatewayReference) {
        this.chargeResponse = GatewayResponse.success(gatewayReference);
        return this;
    }

    @Override
    public PaymentMethod method() {
        return method;
    }

    @Override
    public GatewayResponse charge(ChargeRequest request) {
        charges.add(request);
        return chargeResponse;
    }

    @Override
    public GatewayResponse refund(String gatewayReference, Money amount) {
        refunds.add(new Refund(gatewayReference, amount));
        return refundResponse;
    }

    public List<ChargeRequest> charges() {
        return List.copyOf(charges);
    }

    public List<Refund> refunds() {
        return List.copyOf(refunds);
    }

    public ChargeRequest onlyCharge() {
        if (charges.size() != 1) {
            throw new AssertionError("expected exactly one charge but got " + charges);
        }
        return charges.getFirst();
    }
}
