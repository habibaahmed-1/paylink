package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record InitiatePaymentCommand(
        Long walletId,
        Long customerId,
        String idempotencyKey,
        UUID serviceId,
        String billerAccountRef,
        BigDecimal amount,
        Map<String, String> fields,
        Recipient notificationRecipient,
        boolean agentInitiated,
        Long agentWalletId
) {

    public InitiatePaymentCommand(
            Long walletId,
            Long customerId,
            String idempotencyKey,
            UUID serviceId,
            String billerAccountRef,
            BigDecimal amount,
            Map<String, String> fields
    ) {
        this(walletId, customerId, idempotencyKey, serviceId,
                billerAccountRef, amount, fields, null, false, null);
    }

    public InitiatePaymentCommand(
            Long walletId,
            Long customerId,
            String idempotencyKey,
            UUID serviceId,
            String billerAccountRef,
            BigDecimal amount,
            Map<String, String> fields,
            Recipient notificationRecipient
    ) {
        this(walletId, customerId, idempotencyKey, serviceId,
                billerAccountRef, amount, fields, notificationRecipient, false, null);
    }
}