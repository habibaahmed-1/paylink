package com.paylink.paylink.corepayment.api;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record PaymentRequest(
        Long walletId,
        UUID serviceId,
        String billerAccountRef,
        BigDecimal amount,
        Map<String, String> fields) {
}