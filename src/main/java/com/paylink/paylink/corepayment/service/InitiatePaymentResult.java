package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;

public record InitiatePaymentResult(Payment payment, String reasonCode) {

    public static InitiatePaymentResult accepted(Payment payment) {
        return new InitiatePaymentResult(payment, null);
    }

    public static InitiatePaymentResult rejected(Payment payment, String reasonCode) {
        return new InitiatePaymentResult(payment, reasonCode);
    }

    public boolean isAccepted() {
        return reasonCode == null;
    }
}