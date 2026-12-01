package com.rupeek.maid.dto;

import com.rupeek.maid.domain.payment.Payment;
import com.rupeek.maid.domain.payment.PaymentMethod;
import com.rupeek.maid.domain.payment.PaymentStatus;

import java.math.BigDecimal;

public record PaymentResponseDTO(String id,
                                 String bookingId,
                                 int occurrenceSequence,
                                 BigDecimal amount,
                                 PaymentMethod method,
                                 PaymentStatus status,
                                 String gatewayReference,
                                 BigDecimal refundedAmount) {

    public static PaymentResponseDTO from(Payment payment) {
        return new PaymentResponseDTO(payment.id(), payment.bookingId(), payment.occurrenceSequence(),
                payment.amount().amount(), payment.method(), payment.status(), payment.gatewayReference(),
                payment.refundedAmount().amount());
    }
}
