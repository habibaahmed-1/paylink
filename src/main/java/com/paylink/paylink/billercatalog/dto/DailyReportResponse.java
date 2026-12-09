package com.paylink.paylink.billercatalog.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyReportResponse(
        LocalDate reportDate,
        long successfulTransactionCount,
        BigDecimal totalBillVolume,
        BigDecimal totalFeesCollected,
        BigDecimal totalAgentCommissions,
        BigDecimal netPlatformRevenue
) {
}
