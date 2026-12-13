package com.paylink.paylink.corepayment.service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record InitiatePaymentCommand(
        Long walletId,
        UUID serviceId,
        String billerAccountRef,
        BigDecimal amount,
        Map<String, String> fields) {
}