package com.paylink.paylink.billercatalog.dto;

import java.math.BigDecimal;

public record FeeQuote(
        BigDecimal originalAmount,
        BigDecimal feeAmount,
        BigDecimal totalAmount,
        BigDecimal agentCommission,
        boolean promotionalApplied
) {
}
