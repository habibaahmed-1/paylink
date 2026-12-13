package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.repository.SpringDataPaymentRepository;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.service.PaymentRecheckRunner;
import com.paylink.paylink.integration.service.PaymentRecheckSettlement;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recheck_runner;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "paylink.rechecks.enabled=false"
})
@Sql(scripts = {
        "/db/migration/V2026121202__payment_audit.sql",
        "/db/migration/V2026121303__create_payment_recheck_schedule.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class PaymentRecheckRunnerTest {

    private static final Instant START = Instant.parse("2026-12-13T10:00:00Z");
    private static final String BILLER = "TOPUP_NET";
    private static final BigDecimal AMOUNT = new BigDecimal("50.00");
    private static final BigDecimal FEE = new BigDecimal("1.00");

    @Autowired
    private SpringDataPaymentRepository payments;

    @Autowired
    private PaymentRecheckScheduleRepository schedules;

    @Autowired
    private PaymentRecheckSettlement settlement;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private WalletPort wallet;

    private BillerAdapter biller;
    private PaymentRecheckRunner runner;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM payment_recheck_schedule");
        jdbc.update("DELETE FROM payment_audit_log");
        payments.deleteAll();

        biller = mock(BillerAdapter.class);
        when(biller.billerCode()).thenReturn(BILLER);

        // Call processOneDue with a controlled time instead of starting a background timer.
        runner = new PaymentRecheckRunner(
                schedules, settlement, jdbc, transactionManager, List.of(biller));
    }

    @Test
    void acceptedTopUpWaitsFiveMinutesThenChecksAtOneFiveAndFifteenMinutes() {
        String ref = "PAY-RECHECK-TIMING";
        storePayment(ref, PaymentStatus.SENT_TO_BILLER);
        schedules.scheduleAcceptedTopUp(ref, START);
        when(biller.queryStatus(ref)).thenReturn(
                outcome(BillerOutcome.Kind.PENDING),
                outcome(BillerOutcome.Kind.TIMEOUT),
                outcome(BillerOutcome.Kind.TRANSPORT_ERROR));

        assertFalse(runner.processOneDue(START.plusSeconds(299)));
        assertEquals(PaymentStatus.SENT_TO_BILLER, statusOf(ref));

        Instant unknownSince = START.plusSeconds(300);
        assertTrue(runner.processOneDue(unknownSince));
        assertEquals(PaymentStatus.UNKNOWN, statusOf(ref));
        verify(biller, times(0)).queryStatus(ref);

        for (long offset : List.of(60L, 300L, 900L)) {
            assertFalse(runner.processOneDue(unknownSince.plusSeconds(offset - 1)));
            assertTrue(runner.processOneDue(unknownSince.plusSeconds(offset)));
        }

        verify(biller, times(3)).queryStatus(ref);
        verifyNoInteractions(wallet);
        assertEquals(PaymentStatus.UNKNOWN, statusOf(ref));
        assertEquals(0, scheduleCount(ref));
        assertFalse(runner.processOneDue(unknownSince.plusSeconds(3600)));
    }

    @Test
    void confirmedRecheckCapturesOnceAndAuditsTheAmountIncludingFee() {
        String ref = "PAY-RECHECK-CONFIRMED";
        scheduleUnknown(ref);
        when(biller.queryStatus(ref)).thenReturn(outcome(BillerOutcome.Kind.CONFIRMED));
        when(wallet.captureHeldFunds(ref)).thenReturn(true);

        assertTrue(runner.processOneDue(START.plusSeconds(60)));
        assertFalse(runner.processOneDue(START.plusSeconds(900)));

        assertEquals(PaymentStatus.COMPLETED, statusOf(ref));
        assertEquals(0, scheduleCount(ref));
        assertAudit(ref, "CAPTURE");
        verify(biller).queryStatus(ref);
        verify(wallet).captureHeldFunds(ref);
        verifyNoMoreInteractions(wallet);
    }

    @Test
    void refusedRecheckReleasesOnceAndStoresTheProviderReason() {
        String ref = "PAY-RECHECK-REFUSED";
        scheduleUnknown(ref);
        when(biller.queryStatus(ref)).thenReturn(new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null, "TOPUP_DECLINED", "Top-up declined"));
        when(wallet.releaseHeldFunds(ref)).thenReturn(true);

        assertTrue(runner.processOneDue(START.plusSeconds(60)));
        assertFalse(runner.processOneDue(START.plusSeconds(900)));

        Payment payment = payments.findByPaymentReference(ref).orElseThrow();
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        assertEquals("TOPUP_DECLINED", payment.getReasonCode());
        assertEquals(0, scheduleCount(ref));
        assertAudit(ref, "RELEASE");
        verify(wallet).releaseHeldFunds(ref);
        verifyNoMoreInteractions(wallet);
    }

    @Test
    void unsuccessfulReleaseKeepsTheScheduleAndDoesNotRecordARefund() {
        String ref = "PAY-RECHECK-RELEASE-FAILED";
        scheduleUnknown(ref);
        when(biller.queryStatus(ref)).thenReturn(outcome(BillerOutcome.Kind.REFUSED));
        when(wallet.releaseHeldFunds(ref)).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> runner.processOneDue(START.plusSeconds(60)));

        assertEquals(PaymentStatus.UNKNOWN, statusOf(ref));
        assertEquals(1, scheduleCount(ref));
        assertEquals(List.of(), auditAmounts(ref, "RELEASE"));
        verify(wallet).releaseHeldFunds(ref);
    }

    @Test
    void callbackThatAlreadyCompletedThePaymentCancelsTheDeadline() {
        String ref = "PAY-RECHECK-CALLBACK-FIRST";
        Payment payment = storePayment(ref, PaymentStatus.SENT_TO_BILLER);
        schedules.scheduleAcceptedTopUp(ref, START);

        // Represent the committed result of a callback received before the deadline.
        payment.moveTo(PaymentStatus.COMPLETED);
        payments.saveAndFlush(payment);

        assertTrue(runner.processOneDue(START.plusSeconds(300)));

        assertEquals(PaymentStatus.COMPLETED, statusOf(ref));
        assertEquals(0, scheduleCount(ref));
        verify(biller, times(0)).queryStatus(ref);
        verifyNoInteractions(wallet);
    }

    private void scheduleUnknown(String ref) {
        storePayment(ref, PaymentStatus.UNKNOWN);
        schedules.scheduleUnknownPayment(ref, BILLER, START);
    }

    private Payment storePayment(String ref, PaymentStatus status) {
        Payment payment = new Payment(ref, 11L, 1L, AMOUNT, FEE);
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        if (status == PaymentStatus.UNKNOWN) {
            payment.moveTo(PaymentStatus.UNKNOWN);
        }
        return payments.saveAndFlush(payment);
    }

    private PaymentStatus statusOf(String ref) {
        return payments.findByPaymentReference(ref).orElseThrow().getStatus();
    }

    private int scheduleCount(String ref) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM payment_recheck_schedule
                WHERE payment_reference = ?
                """, Integer.class, ref);
    }

    private List<BigDecimal> auditAmounts(String ref, String action) {
        return jdbc.queryForList("""
                SELECT amount FROM payment_audit_log
                WHERE payment_reference = ? AND action = ?
                """, BigDecimal.class, ref, action);
    }

    private void assertAudit(String ref, String action) {
        assertEquals(List.of(new BigDecimal("51.00")), auditAmounts(ref, action));
    }

    private BillerOutcome outcome(BillerOutcome.Kind kind) {
        return new BillerOutcome(kind, null, null, null);
    }
}