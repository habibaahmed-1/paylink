package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.domain.Payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        boolean success,
        String code,
        String message,
        String paymentReference,
        String status,
        BigDecimal amount,
        BigDecimal fee,
        Instant createdAt) {

    public static PaymentResponse of(Payment payment, boolean success, String code, String message) {
        return new PaymentResponse(success, code, message,
                payment.getPaymentReference(),
                payment.getStatus().name(),
                payment.getAmount(),
                payment.getFee(),
                payment.getCreatedAt());
    }

    public static PaymentResponse error(String code, String message) {
        return new PaymentResponse(false, code, message, null, null, null, null, null);
    }
}