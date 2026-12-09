package com.paylink.paylink.integration.ports;

import java.math.BigDecimal;
import java.util.Map;

public record BillerPayment(
        String paymentReference,
        String billerAccountRef,
        BigDecimal billAmount,
        Map<String, String> fields
) {
}