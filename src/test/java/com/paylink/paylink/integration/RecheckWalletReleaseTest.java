package com.paylink.paylink.integration;

import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.repository.SpringDataPaymentRepository;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.JdbcPaymentNotificationRecipients;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.service.PaymentNotificationListener;
import com.paylink.paylink.integration.service.PaymentNotificationService;
import com.paylink.paylink.integration.service.PaymentRecheckRunner;
import com.paylink.paylink.integration.service.PaymentRecheckSettlement;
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
import java.time.Instant;
import java.util.List;

import static com.paylink.paylink.integration.service.PaymentNotificationService.Channel.SMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:real_wallet_recheck;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "paylink.rechecks.enabled=false",
        "paylink.notifications.enabled=false"
})
@Import(RecheckWalletReleaseTest.Config.class)
@Sql(scripts = {
        "/db/migration/V205__create_wallet_ledger.sql",
        "/db/migration/V2026121202__payment_audit.sql",
        "/db/migration/V2026121303__create_payment_recheck_schedule.sql",
        "/db/migration/V2026121304__create_payment_notification_recipients.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class RecheckWalletReleaseTest {

    @TestConfiguration
    static class Config {

        @Bean
        @Primary
        WalletPort testWallet(LedgerEntryRepository ledger) {
            return new WalletService(ledger);
        }

        @Bean
        PaymentNotificationService.Gateway testGateway() {
            return mock(PaymentNotificationService.Gateway.class);
        }

        @Bean
        PaymentNotificationListener testListener(
                JdbcPaymentNotificationRecipients recipients,
                PaymentNotificationService.Gateway gateway
        ) {
            return new PaymentNotificationListener(
                    recipients, new PaymentNotificationService(gateway));
        }
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private WalletPort wallet;
    @Autowired private SpringDataPaymentRepository payments;
    @Autowired private JdbcPaymentNotificationRecipients recipients;
    @Autowired private PaymentRecheckScheduleRepository schedules;
    @Autowired private PaymentRecheckSettlement settlement;
    @Autowired private PlatformTransactionManager manager;
    @Autowired private PaymentNotificationService.Gateway gateway;

    @Test
    void repeatedRefusalReturnsTheHoldOnceAndSendsOneGuestSms() {
        long walletId = 11L;
        String ref = "PAY-REAL-RELEASE-001";
        String mobile = "01000000002";
        String reason = "The mobile top-up was declined.";
        String message = "Payment " + ref + " failed. " + reason;
        Instant start = Instant.parse("2026-12-13T10:00:00Z");
        var tx = new TransactionTemplate(manager);

        jdbc.update("INSERT INTO wallets (id) VALUES (?)", walletId);

        tx.executeWithoutResult(transaction -> {
            assertTrue(wallet.creditWallet(walletId, new BigDecimal("100.00"), "CREDIT-001"));

            var payment = new Payment(ref, walletId, 1L,
                    new BigDecimal("50.00"), new BigDecimal("1.00"));
            assertTrue(wallet.holdFunds(walletId, payment.totalToHold(), ref));

            payment.moveTo(PaymentStatus.FUNDS_HELD);
            payment.moveTo(PaymentStatus.SENT_TO_BILLER);
            payment.moveTo(PaymentStatus.UNKNOWN);
            payments.saveAndFlush(payment);

            recipients.record(ref, new PaymentNotificationService.Recipient(mobile, null, true));
            schedules.scheduleUnknownPayment(ref, "TOPUP_NET", start);
        });

        assertBalance(walletId, "49.00", "51.00");

        var refusal = new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null, "TOPUP_DECLINED", reason);
        BillerAdapter biller = mock(BillerAdapter.class);
        when(biller.billerCode()).thenReturn("TOPUP_NET");
        when(biller.queryStatus(ref)).thenReturn(refusal);
        when(gateway.send(SMS, mobile, message)).thenReturn(true);

        var runner = new PaymentRecheckRunner(
                schedules, settlement, jdbc, manager, List.of(biller));

        assertTrue(runner.processOneDue(start.plusSeconds(60)));

        // A second delivery of the same outcome must leave the settled payment alone.
        tx.executeWithoutResult(transaction ->
                assertEquals(PaymentRecheckSettlement.Result.STOP_CHECKING,
                        settlement.apply(ref, refusal)));

        assertFalse(runner.processOneDue(start.plusSeconds(300)));
        assertEquals(PaymentStatus.REFUNDED,
                payments.findByPaymentReference(ref).orElseThrow().getStatus());
        assertBalance(walletId, "100.00", "0.00");

        List<BigDecimal> releases = jdbc.queryForList("""
                SELECT available_delta FROM wallet_ledger_entries
                WHERE wallet_id = ? AND reference = ? AND operation_type = 'RELEASE'
                """, BigDecimal.class, walletId, ref);
        assertEquals(List.of(new BigDecimal("51.00")), releases);

        List<BigDecimal> audited = jdbc.queryForList("""
                SELECT amount FROM payment_audit_log
                WHERE payment_reference = ? AND action = 'RELEASE'
                """, BigDecimal.class, ref);
        assertEquals(List.of(new BigDecimal("51.00")), audited);

        verify(gateway).send(SMS, mobile, message);
        verifyNoMoreInteractions(gateway);
    }

    private void assertBalance(long walletId, String available, String held) {
        var balance = wallet.getBalance(walletId);
        assertEquals(0, new BigDecimal(available).compareTo(balance.availableBalance()));
        assertEquals(0, new BigDecimal(held).compareTo(balance.heldBalance()));
    }
}