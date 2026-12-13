package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.shared.events.PaymentCompleted;
import com.paylink.paylink.shared.events.PaymentEvent;
import com.paylink.paylink.shared.events.PaymentFailed;
import com.paylink.paylink.shared.events.PaymentUnknown;

import java.time.Instant;
import java.util.Optional;

public final class PaymentEventFactory {

    private PaymentEventFactory() {
    }

    public static Optional<PaymentEvent> from(Payment payment, Instant at) {
        String reference = payment.getPaymentReference();
        String status = payment.getStatus().name();
        String eventId = reference + ":" + status;

        return switch (payment.getStatus()) {
            case COMPLETED -> Optional.of(
                    new PaymentCompleted(eventId, reference, status, payment.getAmount(), at));
            case FAILED, REFUNDED -> Optional.of(
                    new PaymentFailed(eventId, reference, status, payment.getAmount(), at));
            case UNKNOWN -> Optional.of(
                    new PaymentUnknown(eventId, reference, status, payment.getAmount(), at));
            default -> Optional.empty();
        };
    }
}