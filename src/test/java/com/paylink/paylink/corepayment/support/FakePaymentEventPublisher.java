package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.shared.contracts.PaymentEventPublisher;
import com.paylink.paylink.shared.events.PaymentEvent;

import java.util.ArrayList;
import java.util.List;

public class FakePaymentEventPublisher implements PaymentEventPublisher {

    public final List<PaymentEvent> published = new ArrayList<>();

    @Override
    public void publish(PaymentEvent event) {
        published.add(event);
    }
}