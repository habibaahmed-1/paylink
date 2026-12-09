package com.paylink.paylink.billercatalog.dto;

import com.paylink.paylink.billercatalog.domain.FeeStrategyType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FeeConfigRequest(
        UUID serviceId,
        FeeStrategyType strategyType,
        BigDecimal fixedAmount,
        BigDecimal percentageRate,
        BigDecimal minimumFee,
        BigDecimal tierThreshold,
        BigDecimal lowerTierFee,
        BigDecimal upperTierFee,
        BigDecimal agentCommissionRate,
        Instant promoStart,
        Instant promoEnd
) {
}
