package com.paylink.paylink.billercatalog.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record FeeBreakdown(BigDecimal serviceFee, BigDecimal agentCommission) {
    private static final BigDecimal COMMISSION_RATE = new BigDecimal("0.40");

    public static FeeBreakdown fromFee(BigDecimal fee, boolean isAgentTransaction) {
        BigDecimal normalizedFee = fee.setScale(2, RoundingMode.HALF_UP);
        BigDecimal commission = isAgentTransaction
                ? normalizedFee.multiply(COMMISSION_RATE).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return new FeeBreakdown(normalizedFee, commission);
    }
}
