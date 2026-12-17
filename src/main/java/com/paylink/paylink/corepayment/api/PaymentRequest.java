package com.paylink.paylink.corepayment.api;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record PaymentRequest(
        Long walletId,
        UUID serviceId,
        String billerAccountRef,
        BigDecimal amount,
        Map<String, String> fields,
        String mobileNumber,
        String pushToken,
        Boolean guest,
        Boolean agent,
        Long agentWalletId) {

    public PaymentRequest(
            Long walletId,
            UUID serviceId,
            String billerAccountRef,
            BigDecimal amount,
            Map<String, String> fields) {
        this(walletId, serviceId, billerAccountRef, amount, fields, null, null, null, null, null);
    }

    public PaymentRequest(
            Long walletId,
            UUID serviceId,
            String billerAccountRef,
            BigDecimal amount,
            Map<String, String> fields,
            String mobileNumber,
            String pushToken,
            Boolean guest) {
        this(walletId, serviceId, billerAccountRef, amount, fields, mobileNumber, pushToken, guest, null, null);
    }
}