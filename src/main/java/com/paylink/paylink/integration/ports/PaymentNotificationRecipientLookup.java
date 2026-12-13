package com.paylink.paylink.integration.ports;

import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;

import java.util.Optional;

@FunctionalInterface
public interface PaymentNotificationRecipientLookup {

    Optional<Recipient> findByPaymentReference(String paymentReference);
}