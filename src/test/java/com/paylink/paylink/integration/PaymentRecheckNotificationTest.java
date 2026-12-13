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
import com.paylink.paylink.shared.events.PaymentOutcomeNotification.Rechecked;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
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
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recheck_notification;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "paylink.rechecks.enabled=false"
})
@RecordApplicationEvents
@Sql(scripts = {
        "/db/migration/V2026121202__payment_audit.sql",
        "/db/migration/V2026121303__create_payment_recheck_schedule.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class PaymentRecheckNotificationTest {

    private static final Instant START = Instant.parse("2026-12-13T10:00:00Z");
    private static final String BILLER = "TOPUP_NET";

    @Autowired private SpringDataPaymentRepository payments;
    @Autowired private PaymentRecheckScheduleRepository schedules;
    @Autowired private PaymentRecheckSettlement settlement;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ApplicationEvents events;

    @MockitoBean private WalletPort wallet;

    private BillerAdapter biller;
    private PaymentRecheckRunner runner;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM payment_recheck_schedule");
        biller = mock(BillerAdapter.class);
        when(biller.billerCode()).thenReturn(BILLER);
        runner = new PaymentRecheckRunner(
                schedules, settlement, jdbc, transactionManager, List.of(biller));
    }

    @Test
    void deadlineAndFinalConfirmationPublishOnceEach() {
        String reference = "PAY-RECHECK-EVENT-1";
        storePayment(reference, PaymentStatus.SENT_TO_BILLER);
        schedules.scheduleAcceptedTopUp(reference, START);

        when(biller.queryStatus(reference)).thenReturn(
                new BillerOutcome(BillerOutcome.Kind.PENDING, null, null, null),
                new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "TN-1", null, null));
        when(wallet.captureHeldFunds(reference)).thenReturn(true);

        Rechecked processing = new Rechecked(reference, PaymentStatus.UNKNOWN, null);
        Rechecked completed = new Rechecked(reference, PaymentStatus.COMPLETED, null);

        assertTrue(runner.processOneDue(START.plusSeconds(300)));
        assertEquals(List.of(processing), recordedEvents());

        assertTrue(runner.processOneDue(START.plusSeconds(360)));
        assertEquals(List.of(processing), recordedEvents());

        assertTrue(runner.processOneDue(START.plusSeconds(600)));
        assertFalse(runner.processOneDue(START.plusSeconds(1200)));
        assertEquals(List.of(processing, completed), recordedEvents());
    }

    @Test
    void refusalPublishesOneFailureWithTheProviderReason() {
        String reference = "PAY-RECHECK-EVENT-2";
        storePayment(reference, PaymentStatus.UNKNOWN);
        schedules.scheduleUnknownPayment(reference, BILLER, START);

        String reason = "The mobile top-up was declined.";
        when(biller.queryStatus(reference)).thenReturn(new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null, "TOPUP_DECLINED", reason));
        when(wallet.releaseHeldFunds(reference)).thenReturn(true);

        assertTrue(runner.processOneDue(START.plusSeconds(60)));
        assertFalse(runner.processOneDue(START.plusSeconds(300)));

        assertEquals(PaymentStatus.REFUNDED,
                payments.findByPaymentReference(reference).orElseThrow().getStatus());
        assertEquals(List.of(new Rechecked(reference, PaymentStatus.FAILED, reason)),
                recordedEvents());
    }

    @Test
    void failedWalletReleaseKeepsPaymentUnknownAndPublishesNoEvent() {
        String reference = "PAY-RECHECK-EVENT-3";
        storePayment(reference, PaymentStatus.UNKNOWN);
        schedules.scheduleUnknownPayment(reference, BILLER, START);

        when(biller.queryStatus(reference)).thenReturn(new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null, "TOPUP_DECLINED", "Declined"));
        when(wallet.releaseHeldFunds(reference)).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> runner.processOneDue(START.plusSeconds(60)));

        assertEquals(PaymentStatus.UNKNOWN,
                payments.findByPaymentReference(reference).orElseThrow().getStatus());
        assertTrue(recordedEvents().isEmpty());
    }

    private void storePayment(String reference, PaymentStatus status) {
        var payment = new Payment(reference, 11L, 1L,
                new BigDecimal("50.00"), new BigDecimal("1.00"));
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        if (status == PaymentStatus.UNKNOWN) {
            payment.moveTo(PaymentStatus.UNKNOWN);
        }
        payments.saveAndFlush(payment);
    }

    private List<Rechecked> recordedEvents() {
        return events.stream(Rechecked.class).toList();
    }
}