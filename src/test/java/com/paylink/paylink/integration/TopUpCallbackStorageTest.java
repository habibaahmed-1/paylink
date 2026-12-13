package com.paylink.paylink.integration;

import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.repository.SpringDataPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpNetCallbackHandler;
import com.paylink.paylink.integration.ports.VerifiedCallback;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:topup_callback_storage;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
@Import(TopUpCallbackStorageTest.WalletConfig.class)
@Sql(scripts = {
        "/db/migration/V205__create_wallet_ledger.sql",
        "/db/migration/V2026121302__create_topup_callback_audit.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class TopUpCallbackStorageTest {

    @TestConfiguration
    static class WalletConfig {
        @Bean
        @Primary
        WalletPort callbackTestWallet(LedgerEntryRepository ledger) {
            return new WalletService(ledger);
        }
    }

    @Autowired
    private SpringDataPaymentRepository payments;

    @Autowired
    private TopUpNetCallbackHandler handler;

    @Autowired
    private WalletPort wallet;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void simultaneousCallbacksCaptureTheHoldOnceAndAuditBothDeliveries() throws Exception {
        String reference = "PAY-CALLBACK-001";
        long walletId = 11L;
        BigDecimal amount = new BigDecimal("50.00");
        BigDecimal fee = new BigDecimal("1.00");

        jdbc.update("INSERT INTO wallets (id) VALUES (?)", walletId);
        assertTrue(wallet.creditWallet(walletId, new BigDecimal("100.00"), "CREDIT-001"));

        Payment payment = new Payment(reference, walletId, 1L, amount, fee);
        payment.assignBillerCode("TOPUP_NET");
        assertTrue(wallet.holdFunds(walletId, payment.totalToHold(), reference));
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        payments.saveAndFlush(payment);

        var callback = new VerifiedCallback(
                "TOPUP_NET", reference, "TN-EVENT-001", "a".repeat(64),
                new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "TN-001", null, null)
        );

        var start = new CyclicBarrier(2);
        Callable<Void> deliver = () -> {
            start.await(10, TimeUnit.SECONDS);
            handler.handle(callback);
            return null;
        };

        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(deliver);
            var second = pool.submit(deliver);
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(PaymentStatus.COMPLETED,
                payments.findByPaymentReference(reference).orElseThrow().getStatus());

        List<BigDecimal> captures = jdbc.queryForList("""
                SELECT held_delta FROM wallet_ledger_entries
                WHERE wallet_id = ? AND reference = ? AND operation_type = 'CAPTURE'
                """, BigDecimal.class, walletId, reference);
        assertEquals(List.of(new BigDecimal("-51.00")), captures);

        List<String> decisions = jdbc.queryForList("""
                SELECT decision FROM topup_callback_audit
                WHERE payment_reference = ? AND external_event_id = ?
                ORDER BY decision
                """, String.class, reference, callback.externalEventId());
        assertEquals(List.of("APPLIED", "DUPLICATE"), decisions);
    }

    @Test
    void topUpCallbackForElectroCoPaymentIsAuditedAndLeavesPaymentUnchanged() {
        String reference = "PAY-ELECTRO-CALLBACK-002";
        Payment payment = new Payment(reference, 12L, 2L,
                new BigDecimal("50.00"), new BigDecimal("1.00"));
        payment.assignBillerCode("ELECTRO_CO");
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        payments.saveAndFlush(payment);

        var callback = new VerifiedCallback(
                "TOPUP_NET", reference, "TN-EVENT-002", "b".repeat(64),
                new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "TN-002", null, null)
        );

        handler.handle(callback);

        assertEquals(PaymentStatus.SENT_TO_BILLER,
                payments.findByPaymentReference(reference).orElseThrow().getStatus());

        List<String> decisions = jdbc.queryForList("""
            SELECT decision FROM topup_callback_audit
            WHERE payment_reference = ? AND external_event_id = ?
            """, String.class, reference, callback.externalEventId());
        assertEquals(List.of("UNMATCHED"), decisions);
    }
}