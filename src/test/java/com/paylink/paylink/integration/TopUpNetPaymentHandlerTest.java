package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpPaymentStore;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import com.paylink.paylink.integration.service.PaymentNotificationListener.PaymentStatusChanged;
import com.paylink.paylink.integration.service.TopUpNetPaymentHandler;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static com.paylink.paylink.corepayment.domain.PaymentStatus.COMPLETED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.FAILED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.FUNDS_HELD;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.REFUNDED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.SENT_TO_BILLER;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.UNKNOWN;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.APPLIED;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.CONFLICT;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.DUPLICATE;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.INELIGIBLE;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.UNMATCHED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class TopUpNetPaymentHandlerTest {

    private static final String REF = "PAY-3001";
    private static final String DECLINE_MESSAGE = "The mobile top-up was declined.";

    private final TopUpPaymentStore store = mock(TopUpPaymentStore.class);
    private final WalletPort wallet = mock(WalletPort.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final TopUpNetPaymentHandler handler =
            new TopUpNetPaymentHandler(Optional.of(store), Optional.of(wallet), events);

    private Payment storedPayment() {
        var payment = new Payment(
                REF, 1L, 1L, new BigDecimal("50.00"), new BigDecimal("2.00")
        );
        when(store.findTopUpForUpdate(REF)).thenReturn(Optional.of(payment));
        return payment;
    }

    private Payment sentPayment() {
        Payment payment = storedPayment();
        payment.moveTo(FUNDS_HELD);
        payment.moveTo(SENT_TO_BILLER);
        return payment;
    }

    private VerifiedCallback callback(String eventId, BillerOutcome outcome) {
        return new VerifiedCallback("TOPUP_NET", REF, eventId, "test-hash", outcome);
    }

    private BillerOutcome confirmed() {
        return new BillerOutcome(BillerOutcome.Kind.CONFIRMED, null, null, null);
    }

    private BillerOutcome refused() {
        return new BillerOutcome(
                BillerOutcome.Kind.REFUSED, null, "TOPUP_DECLINED", DECLINE_MESSAGE
        );
    }

    @Test
    void capturesAndPublishesCompletionOnceEvenWithAnotherEventId() {
        Payment payment = sentPayment();
        when(wallet.captureHeldFunds(REF)).thenReturn(true);

        var first = callback("event-1", confirmed());
        var replay = callback("event-2", confirmed());

        handler.handle(first);
        handler.handle(replay);

        assertEquals(COMPLETED, payment.getStatus());
        verify(store).save(REF, payment, first.outcome());
        verify(store).audit(first, APPLIED);
        verify(store).audit(replay, DUPLICATE);
        verify(wallet).captureHeldFunds(REF);
        verify(events).publishEvent(new PaymentStatusChanged(REF, COMPLETED, null));
        verifyNoMoreInteractions(wallet, events);
    }

    @Test
    void repeatedRefusalReleasesOnceAndPublishesOneFailureWithTheReason() {
        Payment payment = sentPayment();
        payment.moveTo(UNKNOWN);
        when(wallet.releaseHeldFunds(REF)).thenReturn(true);

        var event = callback("event-1", refused());

        handler.handle(event);
        handler.handle(event);

        assertEquals(REFUNDED, payment.getStatus());
        verify(store).save(REF, payment, event.outcome());
        verify(store).audit(event, APPLIED);
        verify(store).audit(event, DUPLICATE);
        verify(wallet).releaseHeldFunds(REF);
        verify(events).publishEvent(new PaymentStatusChanged(REF, FAILED, DECLINE_MESSAGE));
        verifyNoMoreInteractions(wallet, events);
    }

    @Test
    void unmatchedReferenceOnlyCreatesAnAuditRecord() {
        when(store.findTopUpForUpdate(REF)).thenReturn(Optional.empty());
        var event = callback("event-1", confirmed());

        handler.handle(event);

        verify(store).audit(event, UNMATCHED);
        verifyNoInteractions(wallet, events);
    }

    @Test
    void unsuccessfulCaptureDoesNotPublishCompletion() {
        Payment payment = sentPayment();
        when(wallet.captureHeldFunds(REF)).thenReturn(false);
        var event = callback("event-1", confirmed());

        assertThrows(ResponseStatusException.class, () -> handler.handle(event));

        assertEquals(SENT_TO_BILLER, payment.getStatus());
        verify(store, never()).save(anyString(), any(), any());
        verify(store, never()).audit(event, APPLIED);
        verifyNoInteractions(events);
    }

    @Test
    void conflictingRefusalDoesNotReverseOrNotifyACompletedPayment() {
        Payment payment = sentPayment();
        payment.moveTo(COMPLETED);
        var event = callback("event-2", refused());

        handler.handle(event);

        assertEquals(COMPLETED, payment.getStatus());
        verify(store).audit(event, CONFLICT);
        verifyNoInteractions(wallet, events);
    }

    @Test
    void callbackBeforeSubmissionDoesNotNotify() {
        storedPayment();
        var event = callback("early-event", confirmed());

        handler.handle(event);

        verify(store).audit(event, INELIGIBLE);
        verifyNoInteractions(wallet, events);
    }

    @Test
    void unsuccessfulReleaseDoesNotPublishFailure() {
        sentPayment();
        when(wallet.releaseHeldFunds(REF)).thenReturn(false);
        var event = callback("event-1", refused());

        assertThrows(ResponseStatusException.class, () -> handler.handle(event));

        verify(store, never()).save(anyString(), any(), any());
        verify(store, never()).audit(event, APPLIED);
        verifyNoInteractions(events);
    }
}