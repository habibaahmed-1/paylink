package com.paylink.paylink.billercatalog.service;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface DailyTransactionSummaryProvider {

    DailyMetrics fetchCompletedMetrics(LocalDate date);

    record DailyMetrics(
            long successfulTransactionCount,
            BigDecimal totalBillVolume,
            BigDecimal totalFeesCollected,
            BigDecimal totalAgentCommissions
    ) {
        public static DailyMetrics empty() {
            return new DailyMetrics(
                    0L,
                    new BigDecimal("0.00"),
                    new BigDecimal("0.00"),
                    new BigDecimal("0.00")
            );
        }
    }
}
