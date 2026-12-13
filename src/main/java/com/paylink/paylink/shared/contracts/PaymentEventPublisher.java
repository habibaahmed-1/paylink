package com.paylink.paylink.shared.contracts;

import com.paylink.paylink.shared.events.PaymentEvent;

public interface PaymentEventPublisher {

    void publish(PaymentEvent event);
}