package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.dto.DailyReportResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;

@Service
public class ReportingService {

    private final DailyTransactionSummaryProvider summaryProvider;

    public ReportingService(DailyTransactionSummaryProvider summaryProvider) {
        this.summaryProvider = summaryProvider;
    }

    public DailyReportResponse generateDailyReport(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("Report date is required");
        }
        if (date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Report date cannot be in the future");
        }

        DailyTransactionSummaryProvider.DailyMetrics metrics = summaryProvider.fetchCompletedMetrics(date);
        if (metrics == null) {
            metrics = DailyTransactionSummaryProvider.DailyMetrics.empty();
        }

        BigDecimal volume = normalize(metrics.totalBillVolume());
        BigDecimal fees = normalize(metrics.totalFeesCollected());
        BigDecimal commissions = normalize(metrics.totalAgentCommissions());
        BigDecimal netRevenue = fees.subtract(commissions).setScale(2, RoundingMode.HALF_UP);
        Map<String, Long> failures = metrics.failuresByBiller() != null ? metrics.failuresByBiller() : Map.of();

        return new DailyReportResponse(
                date,
                metrics.successfulTransactionCount(),
                volume,
                fees,
                commissions,
                netRevenue,
                failures
        );
    }

    private BigDecimal normalize(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
