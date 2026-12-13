package com.paylink.paylink.shared.events;

import java.math.BigDecimal;
import java.time.Instant;

public sealed interface PaymentEvent
        permits PaymentCompleted, PaymentFailed, PaymentUnknown {

    String eventId();

    String paymentReference();

    String status();

    BigDecimal amount();

    Instant occurredAt();
}