package com.paylink.paylink.integration.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.PaymentNotificationRecipientLookup;
import com.paylink.paylink.shared.eventbus.RabbitMqEventBus;
import com.paylink.paylink.shared.events.PaymentOutcomeNotification;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

import jakarta.annotation.PostConstruct;

@Component
@ConditionalOnProperty(
        name = "paylink.notifications.enabled",
        havingValue = "true"
)
public class PaymentNotificationListener {

    

    public record PaymentStatusChanged(
            String paymentReference,
            PaymentStatus status,
            String failureReason
    ) implements PaymentOutcomeNotification {}

    private final PaymentNotificationRecipientLookup recipients;

    private final PaymentNotificationService notifications;

    private final ObjectProvider<RabbitMqEventBus> rabbitEventBus;

    @Autowired
    public PaymentNotificationListener(
            PaymentNotificationRecipientLookup recipients,
            PaymentNotificationService notifications,
            ObjectProvider<RabbitMqEventBus> rabbitEventBus
    ) {
        this.recipients = recipients;
        this.notifications = notifications;
        this.rabbitEventBus = rabbitEventBus;
    }
    
    public PaymentNotificationListener(
            PaymentNotificationRecipientLookup recipients,
            PaymentNotificationService notifications
    ) {
        this(recipients, notifications, null);
    }

    
    @PostConstruct
    public void registerSubscriber() {

        if (rabbitEventBus != null) {
            rabbitEventBus.ifAvailable(bus ->
                    bus.subscribe(
                            RabbitPaymentEvent.class,
                            this::notifyOutcome
                    )
            );
        }
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void onPaymentStatusChanged(
            PaymentOutcomeNotification event
    ) {
        if (rabbitEventBus == null ||
                rabbitEventBus.getIfAvailable() == null) {

            notifyOutcome(event);
        }
    }
    private void notifyOutcome(
            PaymentOutcomeNotification event
    ) {

        switch (event.status()) {

            case COMPLETED, FAILED, UNKNOWN ->
                    recipients.findByPaymentReference(
                            event.paymentReference()
                    ).ifPresent(recipient ->
                            notifications.notifyCustomer(
                                    event.paymentReference(),
                                    event.status(),
                                    event.failureReason(),
                                    recipient
                            )
                    );

            default -> {
                // Ignore other states.
            }
        }
    }
}