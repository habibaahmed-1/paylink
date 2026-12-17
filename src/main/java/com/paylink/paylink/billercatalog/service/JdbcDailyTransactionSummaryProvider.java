package com.paylink.paylink.billercatalog.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class JdbcDailyTransactionSummaryProvider implements DailyTransactionSummaryProvider {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");

    private final JdbcTemplate jdbc;

    public JdbcDailyTransactionSummaryProvider(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public DailyMetrics fetchCompletedMetrics(LocalDate date) {
        OffsetDateTime start = date.atStartOfDay(BUSINESS_ZONE).toInstant().atOffset(ZoneOffset.UTC);
        OffsetDateTime end = date.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant().atOffset(ZoneOffset.UTC);

        DailyMetrics totals = jdbc.queryForObject("""
                SELECT COUNT(*) AS cnt,
                       COALESCE(SUM(amount), 0) AS vol,
                       COALESCE(SUM(fee), 0) AS fees,
                       COALESCE(SUM(agent_commission), 0) AS comms
                FROM payments
                WHERE status = 'COMPLETED'
                  AND created_at >= ?
                  AND created_at < ?
                """,
                (rs, rowNum) -> new DailyMetrics(
                        rs.getLong("cnt"),
                        rs.getBigDecimal("vol"),
                        rs.getBigDecimal("fees"),
                        rs.getBigDecimal("comms")
                ),
                start, end
        );

        Map<String, Long> failures = new LinkedHashMap<>();
        jdbc.query("""
                SELECT biller_code, COUNT(*) AS cnt
                FROM payments
                WHERE status IN ('FAILED', 'REFUNDED')
                  AND biller_code IS NOT NULL
                  AND created_at >= ?
                  AND created_at < ?
                GROUP BY biller_code
                ORDER BY biller_code
                """,
                rs -> {
                    failures.put(rs.getString("biller_code"), rs.getLong("cnt"));
                },
                start, end
        );

        return new DailyMetrics(
                totals != null ? totals.successfulTransactionCount() : 0L,
                totals != null && totals.totalBillVolume() != null ? totals.totalBillVolume() : BigDecimal.ZERO,
                totals != null && totals.totalFeesCollected() != null ? totals.totalFeesCollected() : BigDecimal.ZERO,
                totals != null && totals.totalAgentCommissions() != null ? totals.totalAgentCommissions() : BigDecimal.ZERO,
                failures
        );
    }
}
