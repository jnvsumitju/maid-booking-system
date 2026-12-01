package com.rupeek.maid.service.payment;

/** Normalised gateway outcome, so {@code PaymentService} never branches on the provider. */
public record GatewayResponse(boolean success, String gatewayReference, String failureReason) {

    public static GatewayResponse success(String gatewayReference) {
        return new GatewayResponse(true, gatewayReference, null);
    }

    public static GatewayResponse failure(String reason) {
        return new GatewayResponse(false, null, reason);
    }
}
