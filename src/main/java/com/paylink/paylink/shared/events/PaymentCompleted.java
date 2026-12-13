package com.paylink.paylink.shared.events;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentCompleted(String eventId, String paymentReference, String status,
                               BigDecimal amount, Instant occurredAt) implements PaymentEvent {
}