package com.paylink.paylink.integration;

import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.repository.SpringDataPaymentRepository;
import com.paylink.paylink.integration.service.DailyReconciliationService.Recommendation;
import com.paylink.paylink.integration.service.DailyReconciliationService.SettlementFile;
import com.paylink.paylink.integration.service.ReconciliationSettlementService;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reconciliation_settlement;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "paylink.rechecks.enabled=false",
        "paylink.notifications.enabled=false"
})
@Import(ReconciliationSettlementServiceTest.Config.class)
@Sql(scripts = {
        "/db/migration/V205__create_wallet_ledger.sql",
        "/db/migration/V2026121202__payment_audit.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class ReconciliationSettlementServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 13);
    private static final String BILLER = "TOPUP_NET";
    private static final BigDecimal TOTAL = new BigDecimal("51.00");

    @TestConfiguration
    static class Config {

        @Bean
        @Primary
        WalletPort reconciliationTestWallet(LedgerEntryRepository ledger) {
            return new WalletService(ledger);
        }
    }

    @Autowired private ReconciliationSettlementService service;
    @Autowired private SpringDataPaymentRepository payments;
    @Autowired private WalletPort wallet;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager manager;

    @Test
    void reconciliationSettlesEachHoldOnceAndOnlyWithinTheFileCoverage() {
        String received = "REC-RECEIVED";
        String absent = "REC-ABSENT";
        String otherBiller = "REC-OTHER-BILLER";
        String otherDay = "REC-OTHER-DAY";

        createUnknown(101L, received, BILLER, DAY);
        createUnknown(102L, absent, BILLER, DAY);
        createUnknown(103L, otherBiller, "AQUA_CO", DAY);
        createUnknown(104L, otherDay, BILLER, DAY.minusDays(1));

        // An incomplete file supplies no evidence of non-receipt.
        var incomplete = new SettlementFile(BILLER, DAY, false, Set.of());
        var incompleteReport = service.reconcileAndSettle(incomplete, ZoneOffset.UTC);

        assertEquals(2, incompleteReport.findings().size());
        assertTrue(incompleteReport.findings().stream()
                .allMatch(f -> f.recommendation() == Recommendation.KEEP_UNKNOWN));
        assertUnsettled(101L, received);
        assertUnsettled(102L, absent);

        // The complete file confirms receipt of one payment and absence of the other.
        var complete = new SettlementFile(BILLER, DAY, true, Set.of(received));
        service.reconcileAndSettle(complete, ZoneOffset.UTC);
        service.reconcileAndSettle(complete, ZoneOffset.UTC);

        assertEquals(PaymentStatus.COMPLETED, statusOf(received));
        assertBalance(101L, "49.00", "0.00");
        assertMovement(received, "CAPTURE", List.of(TOTAL));
        assertMovement(received, "RELEASE", List.of());

        assertEquals(PaymentStatus.REFUNDED, statusOf(absent));
        assertBalance(102L, "100.00", "0.00");
        assertMovement(absent, "RELEASE", List.of(TOTAL));
        assertMovement(absent, "CAPTURE", List.of());

        assertUnsettled(103L, otherBiller);
        assertUnsettled(104L, otherDay);
    }

    private void createUnknown(long walletId, String ref, String biller, LocalDate day) {
        new TransactionTemplate(manager).executeWithoutResult(transaction -> {
            jdbc.update("INSERT INTO wallets (id) VALUES (?)", walletId);
            assertTrue(wallet.creditWallet(walletId, new BigDecimal("100.00"), "CREDIT-" + ref));

            var payment = new Payment(ref, walletId, 1L,
                    new BigDecimal("50.00"), new BigDecimal("1.00"));
            payment.assignBillerCode(biller);
            assertTrue(wallet.holdFunds(walletId, payment.totalToHold(), ref));
            payment.moveTo(PaymentStatus.FUNDS_HELD);
            payment.moveTo(PaymentStatus.SENT_TO_BILLER);
            payment.moveTo(PaymentStatus.UNKNOWN);
            payments.saveAndFlush(payment);

            jdbc.update("UPDATE payments SET created_at = ? WHERE payment_reference = ?",
                    day.atTime(12, 0).atOffset(ZoneOffset.UTC), ref);
        });
    }

    private PaymentStatus statusOf(String ref) {
        return payments.findByPaymentReference(ref).orElseThrow().getStatus();
    }

    private void assertUnsettled(long walletId, String ref) {
        assertEquals(PaymentStatus.UNKNOWN, statusOf(ref));
        assertBalance(walletId, "49.00", "51.00");
        assertMovement(ref, "CAPTURE", List.of());
        assertMovement(ref, "RELEASE", List.of());
    }

    private void assertBalance(long walletId, String available, String held) {
        var balance = wallet.getBalance(walletId);
        assertEquals(0, new BigDecimal(available).compareTo(balance.availableBalance()));
        assertEquals(0, new BigDecimal(held).compareTo(balance.heldBalance()));
    }

    private void assertMovement(String ref, String action, List<BigDecimal> expected) {
        List<BigDecimal> ledger = jdbc.queryForList("""
                SELECT -held_delta FROM wallet_ledger_entries
                WHERE reference = ? AND operation_type = ?
                """, BigDecimal.class, ref, action);

        List<BigDecimal> audit = jdbc.queryForList("""
                SELECT amount FROM payment_audit_log
                WHERE payment_reference = ? AND action = ?
                """, BigDecimal.class, ref, action);

        assertEquals(expected, ledger, "Ledger " + action + " for " + ref);
        assertEquals(expected, audit, "Audit " + action + " for " + ref);
    }
}