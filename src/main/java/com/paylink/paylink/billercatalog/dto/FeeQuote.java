package com.paylink.paylink.billercatalog.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;

public record FeeQuote(
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal originalAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal feeAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal agentCommission,
        boolean promotionalApplied
) {
}
