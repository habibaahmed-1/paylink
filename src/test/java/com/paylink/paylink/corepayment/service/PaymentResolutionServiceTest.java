package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentResolutionServiceTest {

    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final FakeWalletPort wallet = new FakeWalletPort();
    private final PaymentResolutionService service =
            new PaymentResolutionService(repository, wallet);

    private Payment storedPayment(PaymentStatus... path) {
        Payment payment = new Payment("PAY-3001", 1L, new BigDecimal("50.00"), new BigDecimal("1.00"));
        for (PaymentStatus status : path) {
            payment.moveTo(status);
        }
        repository.save(payment);
        return payment;
    }

    private BillerOutcome confirmed() {
        return new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "TN-9001", null, null);
    }

    private BillerOutcome refused() {
        return new BillerOutcome(BillerOutcome.Kind.REFUSED, null,
                "TOPUP_DECLINED", "The mobile top-up was declined.");
    }

    private BillerOutcome of(BillerOutcome.Kind kind) {
        return new BillerOutcome(kind, null, null, null);
    }

    @Test
    void confirmedOutcomeCompletesThePaymentAndCapturesOnce() {
        Payment payment = storedPayment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);

        ResolutionResult result = service.receiveConfirmedOutcome("PAY-3001", confirmed());

        assertEquals(ResolutionResult.APPLIED, result);
        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals(1, wallet.captureCalls);
        assertEquals("PAY-3001", wallet.capturedReference);
    }

    @Test
    void duplicateConfirmedCallbackDoesNotCaptureAgain() {
        storedPayment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);

        service.receiveConfirmedOutcome("PAY-3001", confirmed());
        ResolutionResult second = service.receiveConfirmedOutcome("PAY-3001", confirmed());

        assertEquals(ResolutionResult.DUPLICATE, second);
        assertEquals(1, wallet.captureCalls);
    }

    @Test
    void confirmedOutcomeResolvesAnUnknownPayment() {
        Payment payment = storedPayment(
                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN);

        service.receiveConfirmedOutcome("PAY-3001", confirmed());

        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals(1, wallet.captureCalls);
    }

    @Test
    void refusedOutcomeFailsReleasesTheHoldAndRefunds() {
        Payment payment = storedPayment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);

        ResolutionResult result = service.receiveConfirmedOutcome("PAY-3001", refused());

        assertEquals(ResolutionResult.APPLIED, result);
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        assertEquals(1, wallet.releaseCalls);
        assertEquals(0, wallet.captureCalls);
    }

    @Test
    void duplicateRefusedCallbackDoesNotReleaseAgain() {
        storedPayment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);

        service.receiveConfirmedOutcome("PAY-3001", refused());
        ResolutionResult second = service.receiveConfirmedOutcome("PAY-3001", refused());

        assertEquals(ResolutionResult.DUPLICATE, second);
        assertEquals(1, wallet.releaseCalls);
    }

    @Test
    void unknownReferenceChangesNothing() {
        ResolutionResult result = service.receiveConfirmedOutcome("PAY-9999", confirmed());

        assertEquals(ResolutionResult.UNKNOWN_PAYMENT, result);
        assertEquals(0, wallet.captureCalls);
        assertEquals(0, wallet.releaseCalls);
    }

    @Test
    void pendingOutcomeChangesNothing() {
        Payment payment = storedPayment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);

        ResolutionResult result =
                service.receiveConfirmedOutcome("PAY-3001", of(BillerOutcome.Kind.PENDING));

        assertEquals(ResolutionResult.STILL_PENDING, result);
        assertEquals(PaymentStatus.SENT_TO_BILLER, payment.getStatus());
        assertEquals(0, wallet.captureCalls);
        assertEquals(0, wallet.releaseCalls);
    }

    @Test
    void timeoutOnRecheckKeepsTheUnknownPaymentAndNeverRefunds() {
        Payment payment = storedPayment(
                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN);

        ResolutionResult result =
                service.receiveConfirmedOutcome("PAY-3001", of(BillerOutcome.Kind.TIMEOUT));

        assertEquals(ResolutionResult.STILL_PENDING, result);
        assertEquals(PaymentStatus.UNKNOWN, payment.getStatus());
        assertEquals(0, wallet.releaseCalls);
    }

    @Test
    void conflictingOutcomeOnACompletedPaymentIsIgnored() {
        Payment payment = storedPayment(
                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);

        ResolutionResult result = service.receiveConfirmedOutcome("PAY-3001", refused());

        assertEquals(ResolutionResult.IGNORED, result);
        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals(0, wallet.releaseCalls);
    }
}