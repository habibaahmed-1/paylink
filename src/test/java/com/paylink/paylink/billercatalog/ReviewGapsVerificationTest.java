package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.SystemLimitConfig;
import com.paylink.paylink.billercatalog.dto.DailyReportResponse;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.CatalogAuditService;
import com.paylink.paylink.billercatalog.service.DailyTransactionSummaryProvider;
import com.paylink.paylink.billercatalog.service.FeeService;
import com.paylink.paylink.billercatalog.service.ReportingService;
import com.paylink.paylink.billercatalog.service.SystemLimitService;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ReviewGapsVerificationTest {

    private static final UUID ELECTRO_SERVICE_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111101");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void loadRealMigrations() {
        FlywayMigrationTestHelper.applyRealMigrations(jdbcTemplate);
    }

    @Autowired
    private FeeService feeService;

    @Autowired
    private FeePort feePort;

    @Autowired
    private BillerCatalogService catalogService;

    @Autowired
    private SystemLimitService limitService;

    @Autowired
    private SystemLimitsPort limitsPort;

    @Autowired
    private CatalogAuditService auditService;

    @Test
    void sharedContractsFeePortAndLimitsPortWork() {
        assertEquals(new BigDecimal("2.50"), feePort.calculateFee(ELECTRO_SERVICE_ID, new BigDecimal("350.00")));
        assertEquals(new BigDecimal("1.00"), feePort.calculateCommission(ELECTRO_SERVICE_ID, new BigDecimal("2.50")));

        assertEquals(new BigDecimal("5000.00"), limitsPort.getDailyLimitBasic());
        assertEquals(new BigDecimal("30000.00"), limitsPort.getDailyLimitVerified());
        assertEquals(5, limitsPort.getVelocityMaxPayments());
    }

    @Test
    void billerLevelPromotionWaivesFeeForBillerServices() {
        catalogService.updateBillerPromotion(
                "ELECTRO_CO",
                Instant.now().minus(1, ChronoUnit.HOURS),
                Instant.now().plus(1, ChronoUnit.HOURS)
        );

        FeeQuote quote = feeService.calculateQuote(ELECTRO_SERVICE_ID, new BigDecimal("350.00"), true);
        assertTrue(quote.promotionalApplied());
        assertEquals(new BigDecimal("0.00"), quote.feeAmount());
        assertEquals(new BigDecimal("350.00"), quote.totalAmount());
    }

    @Test
    void systemLimitsCanBeUpdatedDynamically() {
        SystemLimitConfig updated = new SystemLimitConfig(
                new BigDecimal("7000.00"),
                new BigDecimal("40000.00"),
                new BigDecimal("10.00"),
                new BigDecimal("15000.00"),
                3,
                120,
                15
        );
        limitService.updateLimits(updated);

        assertEquals(new BigDecimal("7000.00"), limitsPort.getDailyLimitBasic());
        assertEquals(3, limitsPort.getVelocityMaxPayments());
    }

    @Test
    void dailyReportIncludesFailuresByBillerAndAuditRecordsActions() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        DailyTransactionSummaryProvider provider = d -> new DailyTransactionSummaryProvider.DailyMetrics(
                12L,
                new BigDecimal("2400.00"),
                new BigDecimal("30.00"),
                new BigDecimal("12.00"),
                Map.of("ELECTRO_CO", 1L, "AQUA_CO", 3L)
        );
        ReportingService reporting = new ReportingService(provider);
        DailyReportResponse report = reporting.generateDailyReport(yesterday);

        assertEquals(1L, report.failuresByBiller().get("ELECTRO_CO"));
        assertEquals(3L, report.failuresByBiller().get("AQUA_CO"));

        auditService.record("admin@paylink", "UPDATE_LIMITS", "DEFAULT", "Updated daily limit");
        assertFalse(auditService.listAll().isEmpty());
    }
}
