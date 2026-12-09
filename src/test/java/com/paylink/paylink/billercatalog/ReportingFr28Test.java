package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.dto.DailyReportResponse;
import com.paylink.paylink.billercatalog.service.DailyTransactionSummaryProvider;
import com.paylink.paylink.billercatalog.service.EmptyDailyTransactionSummaryProvider;
import com.paylink.paylink.billercatalog.service.ReportingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportingFr28Test {

    @Mock
    private DailyTransactionSummaryProvider summaryProvider;

    @Test
    void fr28_generatesDailyReportWithNetRevenue() {
        LocalDate reportDate = LocalDate.now().minusDays(1);
        when(summaryProvider.fetchCompletedMetrics(reportDate)).thenReturn(
                new DailyTransactionSummaryProvider.DailyMetrics(
                        42L,
                        new BigDecimal("12500.00"),
                        new BigDecimal("210.00"),
                        new BigDecimal("35.50")
                )
        );

        ReportingService reportingService = new ReportingService(summaryProvider);
        DailyReportResponse report = reportingService.generateDailyReport(reportDate);

        assertEquals(reportDate, report.reportDate());
        assertEquals(42L, report.successfulTransactionCount());
        assertEquals(new BigDecimal("12500.00"), report.totalBillVolume());
        assertEquals(new BigDecimal("210.00"), report.totalFeesCollected());
        assertEquals(new BigDecimal("35.50"), report.totalAgentCommissions());
        assertEquals(new BigDecimal("174.50"), report.netPlatformRevenue());
    }

    @Test
    void fr28_emptyFallbackReturnsZeros() {
        ReportingService reportingService = new ReportingService(new EmptyDailyTransactionSummaryProvider());
        DailyReportResponse report = reportingService.generateDailyReport(LocalDate.now());

        assertEquals(0L, report.successfulTransactionCount());
        assertEquals(new BigDecimal("0.00"), report.totalBillVolume());
        assertEquals(new BigDecimal("0.00"), report.netPlatformRevenue());
    }

    @Test
    void fr28_rejectsFutureDateOrNull() {
        ReportingService reportingService = new ReportingService(summaryProvider);

        assertThrows(IllegalArgumentException.class, () -> reportingService.generateDailyReport(null));
        assertThrows(IllegalArgumentException.class, () -> reportingService.generateDailyReport(LocalDate.now().plusDays(1)));
    }
}
