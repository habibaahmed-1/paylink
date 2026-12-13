package com.paylink.paylink.shared.events;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

public interface PaymentOutcomeNotification {

    String paymentReference();

    PaymentStatus status();

    String failureReason();

    record Rechecked(
            String paymentReference,
            PaymentStatus status,
            String failureReason
    ) implements PaymentOutcomeNotification {}
}