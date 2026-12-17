package com.paylink.paylink.shared.audit;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

class PaymentAuditServiceTest {

    private static final String REF = "PAY-3001";

    private AnnotationConfigApplicationContext context;
    private PaymentAuditService audit;
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TestConfig {

        @Bean(destroyMethod = "shutdown")
        EmbeddedDatabase dataSource() {
            return new EmbeddedDatabaseBuilder()
                    .generateUniqueName(true)
                    .setType(EmbeddedDatabaseType.H2)
                    .addScript("classpath:db/migration/V2026121202__payment_audit.sql")
                    .addScript("classpath:db/migration/V2026121403__unique_money_movement_audit.sql")
                    .build();
        }

        @Bean
        JdbcTemplate jdbcTemplate(EmbeddedDatabase dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        PlatformTransactionManager transactionManager(EmbeddedDatabase dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        PaymentAuditService paymentAuditService(JdbcTemplate jdbc) {
            return new PaymentAuditService(jdbc);
        }
    }

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigApplicationContext(TestConfig.class);
        audit = context.getBean(PaymentAuditService.class);
        jdbc = context.getBean(JdbcTemplate.class);
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    @AfterEach
    void closeDatabase() {
        context.close();
    }

    @Test
    void recordsHoldAndReleaseSeparatelyForTheSamePayment() {
        tx.executeWithoutResult(status -> audit.recordMoneyMovement(
                "HOLD", "agent-7", 12L, REF,
                new BigDecimal("352.50"), "Reserve payment and fee"
        ));

        tx.executeWithoutResult(status -> audit.recordMoneyMovement(
                "RELEASE", "payment-service", 12L, REF,
                new BigDecimal("352.50"), "Biller refused payment"
        ));

        var movements = jdbc.query("""
                SELECT action, actor, wallet_id, amount, currency, reason, occurred_at
                FROM payment_audit_log
                WHERE payment_reference = ? AND event_kind = 'MONEY_MOVEMENT'
                ORDER BY action
                """,
                (rs, row) -> new Movement(
                        rs.getString("action"),
                        rs.getString("actor"),
                        rs.getLong("wallet_id"),
                        rs.getBigDecimal("amount"),
                        rs.getString("currency"),
                        rs.getString("reason"),
                        rs.getObject("occurred_at", OffsetDateTime.class)
                ),
                REF
        );

        assertEquals(2, movements.size());

        var hold = movements.get(0);
        var release = movements.get(1);
        assertEquals("HOLD", hold.action());
        assertEquals("agent-7", hold.actor());
        assertEquals("Reserve payment and fee", hold.reason());
        assertEquals("RELEASE", release.action());
        assertEquals("payment-service", release.actor());
        assertEquals("Biller refused payment", release.reason());

        for (var movement : movements) {
            assertEquals(12L, movement.walletId());
            assertEquals(new BigDecimal("352.50"), movement.amount());
            assertEquals("EGP", movement.currency());
            assertNotNull(movement.occurredAt());
        }
    }

    @Test
    void recordsFeeAndAgentCommissionWithTheirOwnAmounts() {
        tx.executeWithoutResult(status -> {
            audit.recordMoneyMovement(
                    "SERVICE_FEE", "payment-service", 90L, REF,
                    new BigDecimal("2.50"), "Service fee on completion"
            );
            audit.recordMoneyMovement(
                    "AGENT_COMMISSION", "payment-service", 22L, REF,
                    new BigDecimal("1.00"), "Commission on completed agent payment"
            );
        });

        var amounts = jdbc.queryForList("""
                SELECT amount FROM payment_audit_log
                WHERE payment_reference = ?
                ORDER BY action
                """, BigDecimal.class, REF);

        assertEquals(List.of(new BigDecimal("1.00"), new BigDecimal("2.50")), amounts);
    }

    @Test
    void recordsAdminAndSupportActionsWithActorAndTarget() {
        tx.executeWithoutResult(status -> {
            audit.recordStaffAction(
                    "DISABLE", "admin-4", "BILLER", "AQUA_CO", "Maintenance"
            );
            audit.recordStaffAction(
                    "BLOCK", "support-9", "ACCOUNT", "ACC-22", "Account review"
            );
        });

        var actions = jdbc.query("""
                SELECT actor, action, target_type, target_id, occurred_at
                FROM payment_audit_log
                WHERE event_kind = 'STAFF_ACTION' AND amount IS NULL
                ORDER BY actor
                """,
                (rs, row) -> {
                    assertNotNull(rs.getObject("occurred_at", OffsetDateTime.class));
                    return String.join("/", rs.getString("actor"), rs.getString("action"),
                            rs.getString("target_type"), rs.getString("target_id"));
                }
        );

        assertEquals(List.of(
                "admin-4/DISABLE/BILLER/AQUA_CO",
                "support-9/BLOCK/ACCOUNT/ACC-22"
        ), actions);
    }

    @Test
    void rollsBackAuditRecordWhenTheCallingTransactionRollsBack() {
        tx.executeWithoutResult(status -> {
            audit.recordMoneyMovement(
                    "HOLD", "agent-7", 12L, REF,
                    new BigDecimal("352.50"), "Reserve payment and fee"
            );

            assertEquals(1, rowCount());
            status.setRollbackOnly();
        });

        assertEquals(0, rowCount());
    }

    @Test
    void requiresAnActiveTransaction() {
        assertThrows(IllegalTransactionStateException.class, () ->
                audit.recordMoneyMovement(
                        "HOLD", "agent-7", 12L, REF,
                        new BigDecimal("352.50"), "Reserve payment and fee"
                )
        );

        assertEquals(0, rowCount());
    }

    private int rowCount() {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_log", Integer.class
        );
    }

    private record Movement(
            String action,
            String actor,
            long walletId,
            BigDecimal amount,
            String currency,
            String reason,
            OffsetDateTime occurredAt
    ) {}

    @Test
    void shouldNotDuplicateTheSameMoneyMovement() {

        tx.executeWithoutResult(status -> {

            audit.recordMoneyMovement(
                    "RELEASE",
                    "WALLET_SYSTEM",
                    12L,
                    REF,
                    new BigDecimal("352.50"),
                    "Wallet ledger RELEASE"
            );

            audit.recordMoneyMovement(
                    "RELEASE",
                    "SYSTEM",
                    12L,
                    REF,
                    new BigDecimal("352.50"),
                    "Biller refused payment"
            );
        });

        assertEquals(1, rowCount());
    }

    @Test
    void shouldRejectConflictingMovementAmount() {

        tx.executeWithoutResult(status ->
                audit.recordMoneyMovement(
                        "HOLD",
                        "SYSTEM",
                        12L,
                        REF,
                        new BigDecimal("100.00"),
                        "Reserve funds"
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                tx.executeWithoutResult(status ->
                        audit.recordMoneyMovement(
                                "HOLD",
                                "SYSTEM",
                                12L,
                                REF,
                                new BigDecimal("200.00"),
                                "Conflicting amount"
                        )
                )
        );

        assertEquals(1, rowCount());
    }
}