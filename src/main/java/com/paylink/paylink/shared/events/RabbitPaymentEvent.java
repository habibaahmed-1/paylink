package com.paylink.paylink.shared.events;

import java.util.Objects;
import java.util.UUID;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

public record RabbitPaymentEvent(
        String eventId,
        String paymentReference,
        PaymentStatus status,
        String failureReason
) implements PaymentEvent {

    public RabbitPaymentEvent {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(paymentReference);
        Objects.requireNonNull(status);
    }

    public static RabbitPaymentEvent from(
            PaymentOutcomeNotification event
    ) {
        Objects.requireNonNull(event);

        return new RabbitPaymentEvent(
                UUID.randomUUID().toString(),
                event.paymentReference(),
                event.status(),
                event.failureReason()
        );
    }
}