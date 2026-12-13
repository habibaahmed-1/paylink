package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.FakePaymentEventPublisher;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.corepayment.support.MutableClock;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.shared.events.PaymentCompleted;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class PaymentResolutionEventsTest {

    private final FakePaymentEventPublisher publisher = new FakePaymentEventPublisher();
    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentResolutionService service = new PaymentResolutionService(
            repository, new FakeWalletPort(),
            new PaymentEventDispatcher(publisher, new MutableClock(Instant.parse("2026-12-13T10:00:00Z"))));

    private void savePaymentSentToBiller() {
        Payment payment = new Payment("PAY-1", 1L, 1L, new BigDecimal("100.00"), new BigDecimal("1.00"));
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        repository.save(payment);
    }

    private static BillerOutcome confirmed() {
        return new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "EXT-1", null, null);
    }

    @Test
    void aConfirmedCallbackPublishesPaymentCompleted() {
        savePaymentSentToBiller();

        service.receiveConfirmedOutcome("PAY-1", confirmed());

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentCompleted.class, publisher.published.get(0));
    }

    @Test
    void aDuplicateCallbackDoesNotPublishTwice() {
        savePaymentSentToBiller();

        service.receiveConfirmedOutcome("PAY-1", confirmed());
        service.receiveConfirmedOutcome("PAY-1", confirmed());

        assertEquals(1, publisher.published.size());
    }

    @Test
    void aRefusedCallbackRecordsTheBillerReason() {
        savePaymentSentToBiller();

        service.receiveConfirmedOutcome("PAY-1",
                new BillerOutcome(BillerOutcome.Kind.REFUSED, "EXT-1", "OVERPAYMENT", null));

        assertEquals("OVERPAYMENT", repository.findByPaymentReference("PAY-1").orElseThrow().getReasonCode());
    }
}