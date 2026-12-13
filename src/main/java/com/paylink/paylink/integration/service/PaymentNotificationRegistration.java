package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.repository.JdbcPaymentNotificationRecipients;
import com.paylink.paylink.integration.service.PaymentNotificationListener.PaymentStatusChanged;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Supplier;

@Service
public class PaymentNotificationRegistration {

    private final PaymentRepository payments;
    private final JdbcPaymentNotificationRecipients recipients;
    private final ApplicationEventPublisher events;

    public PaymentNotificationRegistration(
            PaymentRepository payments,
            JdbcPaymentNotificationRecipients recipients,
            ApplicationEventPublisher events
    ) {
        this.payments = payments;
        this.recipients = recipients;
        this.events = events;
    }

    @Transactional
    public Payment saveWithRecipient(Payment payment, Recipient recipient) {
        Payment saved = payments.save(payment);
        if (recipient != null) {
            recipients.record(saved.getPaymentReference(), recipient);
        }
        return saved;
    }

    @Transactional
    public <T> T recordOutcome(Payment payment, Supplier<T> applyOutcome) {
        PaymentStatus previousStatus = payment.getStatus();
        T result = applyOutcome.get();
        PaymentStatus currentStatus = payment.getStatus();

        if (currentStatus == previousStatus) {
            return result;
        }

        payments.save(payment);

        // A refusal can move through FAILED to REFUNDED in one transaction.
        PaymentStatus notificationStatus = switch (currentStatus) {
            case COMPLETED, UNKNOWN -> currentStatus;
            case FAILED, REFUNDED -> PaymentStatus.FAILED;
            default -> null;
        };

        if (notificationStatus != null) {
            events.publishEvent(new PaymentStatusChanged(
                    payment.getPaymentReference(),
                    notificationStatus,
                    payment.getReasonCode()
            ));
        }
        return result;
    }
}