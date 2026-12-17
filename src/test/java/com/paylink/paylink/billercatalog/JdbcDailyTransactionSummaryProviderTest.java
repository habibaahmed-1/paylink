package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.service.DailyTransactionSummaryProvider;
import com.paylink.paylink.billercatalog.service.JdbcDailyTransactionSummaryProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class JdbcDailyTransactionSummaryProviderTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DailyTransactionSummaryProvider provider;

    @Test
    void aggregatesCompletedVolumesFeesCommissionsAndFailuresByBiller() {
        assertEquals(JdbcDailyTransactionSummaryProvider.class, provider.getClass());

        LocalDate today = LocalDate.now(ZoneId.of("Africa/Cairo"));
        OffsetDateTime noon = today.atTime(12, 0).atZone(ZoneId.of("Africa/Cairo")).toInstant().atOffset(ZoneOffset.UTC);

        jdbc.update("""
                INSERT INTO payments
                    (payment_reference, wallet_id, customer_id, biller_code, amount, fee,
                     agent_commission, status, created_at, status_changed_at)
                VALUES
                    ('REP-1', 1, 1, 'ELECTRO_CO', 350.00, 2.50, 1.00, 'COMPLETED', ?, ?),
                    ('REP-2', 1, 1, 'AQUA_CO', 100.00, 2.50, 0.00, 'COMPLETED', ?, ?),
                    ('REP-3', 1, 1, 'AQUA_CO', 200.00, 2.50, 0.00, 'REFUNDED', ?, ?)
                """, noon, noon, noon, noon, noon, noon);

        var metrics = provider.fetchCompletedMetrics(today);

        assertEquals(2L, metrics.successfulTransactionCount());
        assertEquals(0, new BigDecimal("450.00").compareTo(metrics.totalBillVolume()));
        assertEquals(0, new BigDecimal("5.00").compareTo(metrics.totalFeesCollected()));
        assertEquals(0, new BigDecimal("1.00").compareTo(metrics.totalAgentCommissions()));
        assertEquals(1L, metrics.failuresByBiller().get("AQUA_CO"));
    }
}
