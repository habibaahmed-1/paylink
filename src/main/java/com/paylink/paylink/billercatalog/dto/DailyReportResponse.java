package com.paylink.paylink.billercatalog.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record DailyReportResponse(
        LocalDate reportDate,
        long successfulTransactionCount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalBillVolume,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalFeesCollected,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAgentCommissions,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netPlatformRevenue,
        Map<String, Long> failuresByBiller
) {
    public DailyReportResponse(LocalDate reportDate,
                               long successfulTransactionCount,
                               BigDecimal totalBillVolume,
                               BigDecimal totalFeesCollected,
                               BigDecimal totalAgentCommissions,
                               BigDecimal netPlatformRevenue) {
        this(reportDate, successfulTransactionCount, totalBillVolume, totalFeesCollected,
                totalAgentCommissions, netPlatformRevenue, Map.of());
    }
}
