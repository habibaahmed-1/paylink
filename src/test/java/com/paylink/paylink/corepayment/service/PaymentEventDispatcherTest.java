package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.FakePaymentEventPublisher;
import com.paylink.paylink.corepayment.support.MutableClock;
import com.paylink.paylink.shared.events.PaymentCompleted;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentEventDispatcherTest {

    private final Instant now = Instant.parse("2026-12-13T10:00:00Z");
    private final FakePaymentEventPublisher publisher = new FakePaymentEventPublisher();
    private final PaymentEventDispatcher dispatcher =
            new PaymentEventDispatcher(publisher, new MutableClock(now));

    private static Payment completedPayment() {
        Payment payment = new Payment("PAY-1", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("2.50"));
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        payment.moveTo(PaymentStatus.COMPLETED);
        return payment;
    }

    @Test
    void publishesTheEventOfAFinishedPayment() {
        dispatcher.publishOutcomeOf(completedPayment());

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentCompleted.class, publisher.published.get(0));
        assertEquals(now, publisher.published.get(0).occurredAt());
    }

    @Test
    void publishesNothingForARejectedPayment() {
        Payment rejected = new Payment("PAY-2", 1L, 1L, new BigDecimal("50.00"), new BigDecimal("1.00"));
        rejected.moveTo(PaymentStatus.REJECTED);

        dispatcher.publishOutcomeOf(rejected);

        assertTrue(publisher.published.isEmpty());
    }

    @Test
    void aFailingPublisherDoesNotBreakThePayment() {
        PaymentEventDispatcher broken = new PaymentEventDispatcher(
                event -> { throw new IllegalStateException("bus is down"); }, new MutableClock(now));

        assertDoesNotThrow(() -> broken.publishOutcomeOf(completedPayment()));
    }
}