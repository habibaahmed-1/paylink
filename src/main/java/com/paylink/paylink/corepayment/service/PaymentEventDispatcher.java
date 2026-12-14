package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.shared.contracts.PaymentEventPublisher;
import com.paylink.paylink.shared.events.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;

public class PaymentEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventDispatcher.class);

    private final PaymentEventPublisher publisher;
    private final Clock clock;

    public PaymentEventDispatcher(PaymentEventPublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    public static PaymentEventDispatcher none() {
        return new PaymentEventDispatcher(event -> { }, Clock.systemUTC());
    }

    public void publishOutcomeOf(Payment payment) {
        PaymentEventFactory.from(payment, clock.instant()).ifPresent(this::dispatch);
    }

    private void dispatch(PaymentEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
    }

    private void send(PaymentEvent event) {
        try {
            publisher.publish(event);
        } catch (RuntimeException e) {
            log.warn("Could not publish event {}", event.eventId(), e);
        }
    }
}