package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.corepayment.pattern.chain.PaymentCheck;
import com.paylink.paylink.corepayment.pattern.chain.SinglePaymentLimitCheck;
import com.paylink.paylink.corepayment.support.FakeBillerAdapter;
import com.paylink.paylink.corepayment.support.FakeFeePort;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import com.paylink.paylink.integration.repository.JdbcPaymentNotificationRecipients;
import com.paylink.paylink.integration.service.PaymentNotificationListener.PaymentStatusChanged;
import com.paylink.paylink.integration.service.PaymentNotificationRegistration;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import org.springframework.context.ApplicationEventPublisher;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final FakeWalletPort wallet = new FakeWalletPort();
    private final FakeFeePort feePort = new FakeFeePort();
    private final FakeBillerAdapter biller = new FakeBillerAdapter();
    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final JdbcPaymentNotificationRecipients recipients =
            mock(JdbcPaymentNotificationRecipients.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PaymentNotificationRegistration notificationRegistration =
            new PaymentNotificationRegistration(repository, recipients, events);

    private final PaymentRecheckScheduleRepository schedules =
            mock(PaymentRecheckScheduleRepository.class);

    private final UUID serviceId = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final AtomicInteger counter = new AtomicInteger(1000);

    private PaymentService serviceWith(PaymentCheck... checks) {
        return serviceFor(biller, checks);
    }

    private PaymentService serviceFor(FakeBillerAdapter adapter, PaymentCheck... checks) {
        when(schedules.lockPaymentStatus(anyString())).thenAnswer(invocation -> {
            String reference = invocation.getArgument(0);
            return repository.findByPaymentReference(reference).orElseThrow().getStatus();
        });

        return new PaymentService(
                feePort,
                wallet,
                repository,
                new PaymentChecksService(List.of(checks)),
                id -> adapter,
                () -> "PAY-" + counter.incrementAndGet(),
                schedules,
                TransactionOperations.withoutTransaction(),
                notificationRegistration
        );
    }

    private InitiatePaymentCommand commandWithKey(String key, String amount) {
        return new InitiatePaymentCommand(
                1L, 1L, key, serviceId, "12345678", new BigDecimal(amount), Map.of());
    }

    private InitiatePaymentCommand command(String amount) {
        return commandWithKey("KEY-1", amount);
    }

    private InitiatePaymentResult pay(String amount) {
        return serviceWith(p -> CheckResult.ok()).initiatePayment(command(amount));
    }

    private BillerOutcome outcome(BillerOutcome.Kind kind) {
        return new BillerOutcome(kind, null, null, null);
    }

    @Test
    void holdsBillPlusFeeWhenAllChecksPass() {
        pay("350.00");

        assertEquals(0, new BigDecimal("352.50").compareTo(wallet.heldAmount));
        assertEquals("PAY-1001", wallet.heldReference);
        assertEquals(1L, wallet.heldWalletId);
    }

    @Test
    void usesTheFeeFromFeePort() {
        InitiatePaymentResult result = pay("350.00");

        assertEquals(serviceId, feePort.askedService);
        assertEquals(0, new BigDecimal("350.00").compareTo(feePort.askedAmount));
        assertEquals(0, new BigDecimal("2.50").compareTo(result.payment().getFee()));
    }

    @Test
    void rejectsAndHoldsNothingWhenACheckFails() {
        InitiatePaymentResult result = serviceWith(p -> CheckResult.rejected("VELOCITY_BLOCKED"))
                .initiatePayment(command("350.00"));

        assertFalse(result.isAccepted());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("VELOCITY_BLOCKED", result.reasonCode());
        assertEquals(0, wallet.holdCalls);
        assertEquals(0, biller.submitCalls);
        verifyNoInteractions(events);
    }

    @Test
    void rejectsWhenTheWalletCannotHoldTheFunds() {
        wallet.holdResult = false;

        InitiatePaymentResult result = pay("350.00");

        assertFalse(result.isAccepted());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("INSUFFICIENT_FUNDS", result.reasonCode());
        assertEquals(0, biller.submitCalls);
    }

    @Test
    void realSingleLimitCheckRejectsAnAmountAboveTheMaximum() {
        InitiatePaymentResult result = serviceWith(new SinglePaymentLimitCheck(new FakeSystemLimitsPort()))
                .initiatePayment(command("10000.01"));

        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("LIMIT_EXCEEDED", result.reasonCode());
        assertEquals(0, wallet.holdCalls);
    }

    @Test
    void sendsOnlyTheBillAmountToTheBiller() {
        pay("350.00");

        assertEquals(1, biller.submitCalls);
        assertEquals("PAY-1001", biller.lastRequest.paymentReference());
        assertEquals("12345678", biller.lastRequest.billerAccountRef());
        assertEquals(0, new BigDecimal("350.00").compareTo(biller.lastRequest.billAmount()));
    }

    @Test
    void confirmedOutcomeCompletesThePaymentAndCapturesTheFunds() {
        biller.nextOutcome = outcome(BillerOutcome.Kind.CONFIRMED);

        InitiatePaymentResult result = pay("350.00");

        assertTrue(result.isAccepted());
        assertEquals(PaymentStatus.COMPLETED, result.payment().getStatus());
        assertEquals(1, wallet.captureCalls);
        assertEquals("PAY-1001", wallet.capturedReference);
        assertEquals(0, wallet.releaseCalls);
        verify(events).publishEvent(
                new PaymentStatusChanged("PAY-1001", PaymentStatus.COMPLETED, null));
    }

    @Test
    void refusedOutcomeFailsReleasesTheHoldAndRefunds() {
        biller.nextOutcome = new BillerOutcome(BillerOutcome.Kind.REFUSED, null,
                "OVERPAYMENT", "Payment amount exceeds the bill amount.");

        InitiatePaymentResult result = pay("350.00");

        assertFalse(result.isAccepted());
        assertEquals("OVERPAYMENT", result.reasonCode());
        assertEquals(PaymentStatus.REFUNDED, result.payment().getStatus());
        assertEquals(1, wallet.releaseCalls);
        assertEquals("PAY-1001", wallet.releasedReference);
        assertEquals(0, wallet.captureCalls);
    }

    @Test
    void paymentStaysFailedWhenTheHoldCannotBeReleased() {
        biller.nextOutcome = new BillerOutcome(BillerOutcome.Kind.REFUSED, null,
                "OVERPAYMENT", "Payment amount exceeds the bill amount.");
        wallet.releaseResult = false;

        InitiatePaymentResult result = pay("350.00");

        assertEquals(PaymentStatus.FAILED, result.payment().getStatus());
    }

    @Test
    void pendingOutcomeKeepsThePaymentSentAndTheFundsHeld() {
        FakeBillerAdapter topUp = new FakeBillerAdapter() {
            @Override
            public String billerCode() {
                return "TOPUP_NET";
            }
        };
        topUp.nextOutcome = outcome(BillerOutcome.Kind.PENDING);

        InitiatePaymentResult result = serviceFor(topUp, p -> CheckResult.ok())
                .initiatePayment(command("350.00"));

        assertTrue(result.isAccepted());
        assertEquals(PaymentStatus.SENT_TO_BILLER, result.payment().getStatus());
        assertEquals(0, wallet.captureCalls);
        assertEquals(0, wallet.releaseCalls);
        verify(schedules).scheduleAcceptedTopUp(
                eq(result.payment().getPaymentReference()), any(Instant.class));
    verifyNoInteractions(events);
    }

    @Test
    void timeoutMovesToUnknownAndKeepsTheFundsHeld() {
        biller.nextOutcome = outcome(BillerOutcome.Kind.TIMEOUT);

        InitiatePaymentResult result = pay("350.00");

        assertEquals(PaymentStatus.UNKNOWN, result.payment().getStatus());
        assertEquals(0, wallet.captureCalls);
        assertEquals(0, wallet.releaseCalls);
        verify(events).publishEvent(
                new PaymentStatusChanged("PAY-1001", PaymentStatus.UNKNOWN, null));
    }

    @Test
    void timeoutSchedulesAStatusCheckUsingTheOriginalPaymentReference() {
        biller.nextOutcome = outcome(BillerOutcome.Kind.TIMEOUT);

        InitiatePaymentResult result = pay("350.00");

        String reference = result.payment().getPaymentReference();
        assertEquals(biller.lastRequest.paymentReference(), reference);
        verify(schedules).scheduleUnknownPayment(
                eq(reference), eq(biller.billerCode()), any(Instant.class));
        assertEquals(1, biller.submitCalls);
    }

    @Test
    void transportErrorIsTreatedAsUnknownAndNeverRefunded() {
        biller.nextOutcome = outcome(BillerOutcome.Kind.TRANSPORT_ERROR);

        InitiatePaymentResult result = pay("350.00");

        assertEquals(PaymentStatus.UNKNOWN, result.payment().getStatus());
        assertEquals(0, wallet.releaseCalls);
        verify(schedules).scheduleUnknownPayment(
                eq(result.payment().getPaymentReference()),
                eq(biller.billerCode()),
                any(Instant.class));
    }

    @Test
    void savesThePaymentBeforeCallingTheBiller() {
        AtomicBoolean wasSaved = new AtomicBoolean(false);
        biller.onSubmit = () -> wasSaved.set(
                repository.findByPaymentReference("PAY-1001").isPresent());

        pay("350.00");

        assertTrue(wasSaved.get());
    }

    @Test
    void savesAgainAfterTheBillerAnswers() {
        pay("350.00");

        assertEquals(2, repository.saveCalls);
    }

    @Test
    void savesARejectedPaymentOnce() {
        wallet.holdResult = false;

        pay("350.00");

        assertEquals(1, repository.saveCalls);
        assertEquals(PaymentStatus.REJECTED,
                repository.findByPaymentReference("PAY-1001").orElseThrow().getStatus());
    }

    @Test
    void replayWithTheSameKeyAndDetailsReturnsTheOriginalWithoutNewWork() {
        PaymentService service = serviceWith(p -> CheckResult.ok());

        InitiatePaymentResult first = service.initiatePayment(command("350.00"));
        InitiatePaymentResult replay = service.initiatePayment(command("350.00"));

        assertEquals(first.payment().getPaymentReference(), replay.payment().getPaymentReference());
        assertEquals(1, wallet.holdCalls);
        assertEquals(1, biller.submitCalls);
        verify(events).publishEvent(
                new PaymentStatusChanged("PAY-1001", PaymentStatus.COMPLETED, null));
        verifyNoMoreInteractions(events);
    }

    @Test
    void replayOfARejectedPaymentReturnsTheSameRejection() {
        wallet.holdResult = false;
        PaymentService service = serviceWith(p -> CheckResult.ok());

        service.initiatePayment(command("350.00"));
        InitiatePaymentResult replay = service.initiatePayment(command("350.00"));

        assertFalse(replay.isAccepted());
        assertEquals("INSUFFICIENT_FUNDS", replay.reasonCode());
        assertEquals(1, wallet.holdCalls);
    }

    @Test
    void sameKeyWithDifferentDetailsIsAConflictAndChangesNothing() {
        PaymentService service = serviceWith(p -> CheckResult.ok());

        service.initiatePayment(command("350.00"));
        InitiatePaymentResult conflict = service.initiatePayment(command("351.00"));

        assertFalse(conflict.isAccepted());
        assertEquals("DUPLICATE_CONFLICT", conflict.reasonCode());
        assertEquals(PaymentStatus.COMPLETED, conflict.payment().getStatus());
        assertEquals(1, wallet.holdCalls);
        assertEquals(1, biller.submitCalls);
    }

    @Test
    void aNewKeyCreatesANewPayment() {
        PaymentService service = serviceWith(p -> CheckResult.ok());

        InitiatePaymentResult first = service.initiatePayment(commandWithKey("KEY-1", "350.00"));
        InitiatePaymentResult second = service.initiatePayment(commandWithKey("KEY-2", "350.00"));

        assertEquals("PAY-1001", first.payment().getPaymentReference());
        assertEquals("PAY-1002", second.payment().getPaymentReference());
        assertEquals(2, wallet.holdCalls);
    }

    @Test
    void theIdempotencyKeyIsRequired() {
        PaymentService service = serviceWith(p -> CheckResult.ok());

        assertThrows(IllegalArgumentException.class,
                () -> service.initiatePayment(commandWithKey(" ", "350.00")));
    }

    @Test
    void recordsGuestBeforeSubmissionAndPublishesFailureAfterARefund() {
        var guest = new Recipient("01000000002", null, true);
        var guestCommand = new InitiatePaymentCommand(
                1L, 1L, "KEY-GUEST", serviceId, "W-1001",
                new BigDecimal("150.00"), Map.of(), guest);

        biller.onSubmit = () -> verify(recipients).record("PAY-1001", guest);
        biller.nextOutcome = new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null,
                "OVERPAYMENT", "Payment amount exceeds the bill amount.");

        InitiatePaymentResult result = serviceWith(p -> CheckResult.ok())
                .initiatePayment(guestCommand);

        assertEquals(PaymentStatus.REFUNDED, result.payment().getStatus());
        verify(events).publishEvent(
                new PaymentStatusChanged("PAY-1001", PaymentStatus.FAILED, "OVERPAYMENT"));
        verifyNoMoreInteractions(events);
    }
    
    @Test
    void rejectsAndHoldsNothingWhenTheServiceIsDisabled() {
        PaymentService service = new PaymentService(
                feePort,
                wallet,
                repository,
                new PaymentChecksService(List.of()),
                id -> { throw new ServiceDisabledException("inactive"); },
                () -> "PAY-" + counter.incrementAndGet(),
                schedules,
                TransactionOperations.withoutTransaction(),
                notificationRegistration);

        InitiatePaymentResult result = service.initiatePayment(command("350.00"));

        assertEquals("SERVICE_DISABLED", result.reasonCode());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals(0, wallet.holdCalls);
        assertEquals(0, biller.submitCalls);
    }
}
