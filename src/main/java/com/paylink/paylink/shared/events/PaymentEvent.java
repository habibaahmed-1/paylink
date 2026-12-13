package com.paylink.paylink.shared.events;

public interface PaymentEvent {

    String eventId();

    String paymentReference();

    String routingKey();
}