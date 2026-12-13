package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.shared.events.PaymentCompleted;
import com.paylink.paylink.shared.events.PaymentEvent;
import com.paylink.paylink.shared.events.PaymentFailed;
import com.paylink.paylink.shared.events.PaymentUnknown;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentEventFactoryTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private static Payment payment(PaymentStatus... path) {
        Payment payment = new Payment("PAY-1", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("2.50"));
        for (PaymentStatus next : path) {
            payment.moveTo(next);
        }
        return payment;
    }

    @Test
    void completedPaymentBecomesPaymentCompleted() {
        Payment payment = payment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);

        PaymentEvent event = PaymentEventFactory.from(payment, NOW).orElseThrow();

        assertInstanceOf(PaymentCompleted.class, event);
        assertEquals("PAY-1", event.paymentReference());
        assertEquals("COMPLETED", event.status());
        assertEquals(0, new BigDecimal("350.00").compareTo(event.amount()));
        assertEquals(NOW, event.occurredAt());
    }

    @Test
    void failedAndRefundedPaymentsBecomePaymentFailed() {
        Payment failed = payment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.FAILED);
        Payment refunded = payment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
                PaymentStatus.FAILED, PaymentStatus.REFUNDED);

        assertInstanceOf(PaymentFailed.class, PaymentEventFactory.from(failed, NOW).orElseThrow());
        assertInstanceOf(PaymentFailed.class, PaymentEventFactory.from(refunded, NOW).orElseThrow());
    }

    @Test
    void unknownPaymentBecomesPaymentUnknown() {
        Payment payment = payment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN);

        assertInstanceOf(PaymentUnknown.class, PaymentEventFactory.from(payment, NOW).orElseThrow());
    }

    @Test
    void otherStatusesPublishNothing() {
        assertTrue(PaymentEventFactory.from(payment(), NOW).isEmpty());
        assertTrue(PaymentEventFactory.from(payment(PaymentStatus.FUNDS_HELD), NOW).isEmpty());
        assertTrue(PaymentEventFactory.from(payment(PaymentStatus.REJECTED), NOW).isEmpty());
    }

    @Test
    void theEventIdIsStableSoConsumersCanIgnoreRepeats() {
        Payment payment = payment(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);

        String first = PaymentEventFactory.from(payment, NOW).orElseThrow().eventId();
        String second = PaymentEventFactory.from(payment, NOW.plusSeconds(30)).orElseThrow().eventId();

        assertEquals(first, second);
    }
}