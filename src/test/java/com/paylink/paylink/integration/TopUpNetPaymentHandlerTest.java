package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpPaymentStore;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import com.paylink.paylink.integration.service.TopUpNetPaymentHandler;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static com.paylink.paylink.corepayment.domain.PaymentStatus.COMPLETED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.FUNDS_HELD;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.REFUNDED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.SENT_TO_BILLER;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.UNKNOWN;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.APPLIED;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.CONFLICT;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.DUPLICATE;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.UNMATCHED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class TopUpNetPaymentHandlerTest {

    private static final String REF = "PAY-3001";

    private final TopUpPaymentStore store = mock(TopUpPaymentStore.class);
    private final WalletPort wallet = mock(WalletPort.class);

    private final TopUpNetPaymentHandler handler =
            new TopUpNetPaymentHandler(Optional.of(store), Optional.of(wallet));

    private Payment sentPayment() {
        var payment = new Payment(
                "PAY-3001",
                1L,
                1L,
                new BigDecimal("50.00"),
                new BigDecimal("2.00")
        );
        payment.moveTo(FUNDS_HELD);
        payment.moveTo(SENT_TO_BILLER);
        when(store.findTopUpForUpdate(REF)).thenReturn(Optional.of(payment));
        return payment;
    }

    private VerifiedCallback callback(String eventId, BillerOutcome.Kind kind) {
        return new VerifiedCallback(
                "TopUpNet",
                REF,
                eventId,
                "test-hash",
                new BillerOutcome(kind, null, null, null)
        );
    }

    @Test
    void capturesOnceEvenIfFinalResultIsDeliveredWithAnotherEventId() {
        var payment = sentPayment();
        when(wallet.captureHeldFunds(REF)).thenReturn(true);

        var first = callback("event-1", BillerOutcome.Kind.CONFIRMED);
        var replay = callback("event-2", BillerOutcome.Kind.CONFIRMED);

        handler.handle(first);
        handler.handle(replay);

        assertEquals(COMPLETED, payment.getStatus());
        verify(wallet).captureHeldFunds(REF);
        verifyNoMoreInteractions(wallet);
        verify(store).save(REF, payment, first.outcome());
        verify(store).audit(first, APPLIED);
        verify(store).audit(replay, DUPLICATE);
    }

    @Test
    void releasesUnknownPaymentOnlyOnce() {
        var payment = sentPayment();
        payment.moveTo(UNKNOWN);
        when(wallet.releaseHeldFunds(REF)).thenReturn(true);

        var event = callback("event-1", BillerOutcome.Kind.REFUSED);

        handler.handle(event);
        handler.handle(event);

        assertEquals(REFUNDED, payment.getStatus());
        verify(wallet).releaseHeldFunds(REF);
        verifyNoMoreInteractions(wallet);
        verify(store).save(REF, payment, event.outcome());
        verify(store).audit(event, APPLIED);
        verify(store).audit(event, DUPLICATE);
    }

    @Test
    void logsUnmatchedReferenceWithoutCallingWallet() {
        when(store.findTopUpForUpdate(REF)).thenReturn(Optional.empty());
        var event = callback("event-1", BillerOutcome.Kind.CONFIRMED);

        handler.handle(event);

        verify(store).audit(event, UNMATCHED);
        verifyNoInteractions(wallet);
    }

    @Test
    void doesNotAcknowledgeUnsuccessfulCapture() {
        var payment = sentPayment();
        when(wallet.captureHeldFunds(REF)).thenReturn(false);
        var event = callback("event-1", BillerOutcome.Kind.CONFIRMED);

        assertThrows(ResponseStatusException.class, () -> handler.handle(event));

        assertEquals(SENT_TO_BILLER, payment.getStatus());
        verify(store, never()).save(anyString(), any(), any());
        verify(store, never()).audit(event, APPLIED);
    }

    @Test
    void doesNotReverseACompletedPaymentOnConflictingCallback() {
        var payment = sentPayment();
        payment.moveTo(COMPLETED);
        var event = callback("event-2", BillerOutcome.Kind.REFUSED);

        handler.handle(event);

        assertEquals(COMPLETED, payment.getStatus());
        verify(store).audit(event, CONFLICT);
        verifyNoInteractions(wallet);
    }
}