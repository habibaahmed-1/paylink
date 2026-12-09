package com.paylink.paylink.billercatalog.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public interface DailyTransactionSummaryProvider {

    DailyMetrics fetchCompletedMetrics(LocalDate date);

    record DailyMetrics(
            long successfulTransactionCount,
            BigDecimal totalBillVolume,
            BigDecimal totalFeesCollected,
            BigDecimal totalAgentCommissions,
            Map<String, Long> failuresByBiller
    ) {
        public DailyMetrics(long successfulTransactionCount,
                            BigDecimal totalBillVolume,
                            BigDecimal totalFeesCollected,
                            BigDecimal totalAgentCommissions) {
            this(successfulTransactionCount, totalBillVolume, totalFeesCollected, totalAgentCommissions, Map.of());
        }

        public static DailyMetrics empty() {
            return new DailyMetrics(
                    0L,
                    new BigDecimal("0.00"),
                    new BigDecimal("0.00"),
                    new BigDecimal("0.00"),
                    Map.of()
            );
        }
    }
}
