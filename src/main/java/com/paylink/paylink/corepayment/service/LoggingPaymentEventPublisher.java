package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.shared.contracts.PaymentEventPublisher;
import com.paylink.paylink.shared.events.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingPaymentEventPublisher implements PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingPaymentEventPublisher.class);

    @Override
    public void publish(PaymentEvent event) {
        log.info("Payment event {} for {}", event.eventId(), event.paymentReference());
    }
}