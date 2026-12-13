package com.paylink.paylink.shared.events;

import java.util.Locale;

public interface PaymentEvent extends PaymentOutcomeNotification {

    String eventId();

    default String routingKey() {
        return "payment." +
                status().name().toLowerCase(Locale.ROOT);
    }
}