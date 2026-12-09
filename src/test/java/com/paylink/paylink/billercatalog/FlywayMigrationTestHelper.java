package com.paylink.paylink.billercatalog;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

final class FlywayMigrationTestHelper {

    private static final List<String> MIGRATIONS = List.of(
            "db/migration/V201__create_biller_catalog_tables.sql",
            "db/migration/V202__fix_fee_seed.sql",
            "db/migration/V203__add_limits_biller_promo_and_audit.sql",
            "db/migration/V204__fix_min_amount.sql"
    );

    private FlywayMigrationTestHelper() {
    }

    static void applyRealMigrations(JdbcTemplate jdbcTemplate) {
        try {
            for (String path : MIGRATIONS) {
                String sql = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
                for (String stmt : sql.split(";")) {
                    String trimmed = stmt.trim();
                    String start = trimmed.toUpperCase();
                    // DDL commits the test transaction in H2, so only data statements run
                    if (start.startsWith("INSERT") || start.startsWith("UPDATE")) {
                        jdbcTemplate.execute(trimmed.replaceAll(
                                "(?is)\\s+ON\\s+CONFLICT\\s*\\([^)]+\\)\\s*DO\\s+NOTHING", ""));
                    }
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to apply Flyway migration scripts", e);
        }
    }
}
