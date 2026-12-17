package com.paylink.paylink.shared.events;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

public record RabbitPaymentEvent(
        String eventId,
        String paymentReference,
        PaymentStatus status,
        String failureReason
) implements PaymentOutcomeNotification {

    public RabbitPaymentEvent {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(paymentReference);
        Objects.requireNonNull(status);
    }

    public String routingKey() {
        return "payment." +
                status.name().toLowerCase(Locale.ROOT);
    }

    public static RabbitPaymentEvent from(
            PaymentOutcomeNotification event
    ) {
        Objects.requireNonNull(event);

        if (event instanceof RabbitPaymentEvent rabbitEvent) {
            return rabbitEvent;
        }

        return new RabbitPaymentEvent(
                UUID.randomUUID().toString(),
                event.paymentReference(),
                event.status(),
                event.failureReason()
        );
    }

    public static RabbitPaymentEvent from(PaymentEvent event) {

        Objects.requireNonNull(event);

        return new RabbitPaymentEvent(
                event.eventId(),
                event.paymentReference(),
                PaymentStatus.valueOf(event.status()),
                null
        );
    }
}