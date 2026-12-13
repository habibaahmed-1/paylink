package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.PaymentNotificationRecipientLookup;
import com.paylink.paylink.shared.events.PaymentOutcomeNotification;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnProperty(name = "paylink.notifications.enabled", havingValue = "true")
public class PaymentNotificationListener {

    public record PaymentStatusChanged(
            String paymentReference,
            PaymentStatus status,
            String failureReason
    ) implements PaymentOutcomeNotification {}

    private final PaymentNotificationRecipientLookup recipients;
    private final PaymentNotificationService notifications;

    public PaymentNotificationListener(
            PaymentNotificationRecipientLookup recipients,
            PaymentNotificationService notifications
    ) {
        this.recipients = recipients;
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaymentStatusChanged(PaymentOutcomeNotification event) {
        switch (event.status()) {
            case COMPLETED, FAILED, UNKNOWN ->
                    recipients.findByPaymentReference(event.paymentReference())
                            .ifPresent(recipient -> notifications.notifyCustomer(
                                    event.paymentReference(),
                                    event.status(),
                                    event.failureReason(),
                                    recipient
                            ));
            default -> {
                // Other payment states do not trigger an outcome notification.
            }
        }
    }
}