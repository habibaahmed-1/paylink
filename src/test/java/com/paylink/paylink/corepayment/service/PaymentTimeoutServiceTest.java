package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.FakePaymentEventPublisher;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.corepayment.support.MutableClock;
import com.paylink.paylink.shared.events.PaymentUnknown;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class PaymentTimeoutServiceTest {

    private final Instant now = Instant.parse("2026-12-13T10:00:00Z");
    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentTimeoutService service = new PaymentTimeoutService(
            repository, new MutableClock(now), Duration.ofMinutes(5));

    private Payment sentPayment(String reference, Instant sentAt) {
        Payment payment = new Payment(reference, 1L, 1L,
                new BigDecimal("50.00"), new BigDecimal("1.00"));
        payment.moveTo(PaymentStatus.FUNDS_HELD, sentAt);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER, sentAt);
        repository.save(payment);
        return payment;
    }

    @Test
    void paymentWaitingMoreThanFiveMinutesBecomesUnknown() {
        Payment payment = sentPayment("PAY-1",
                now.minus(Duration.ofMinutes(5)).minusSeconds(1));

        int moved = service.markStalePaymentsUnknown();

        assertEquals(1, moved);
        assertEquals(PaymentStatus.UNKNOWN, payment.getStatus());
        assertEquals(now, payment.getStatusChangedAt());
    }

    @Test
    void paymentWaitingLessThanFiveMinutesIsLeftAlone() {
        Payment payment = sentPayment("PAY-1", now.minus(Duration.ofMinutes(4)));

        int moved = service.markStalePaymentsUnknown();

        assertEquals(0, moved);
        assertEquals(PaymentStatus.SENT_TO_BILLER, payment.getStatus());
    }

    @Test
    void onlyPaymentsSentToTheBillerAreTouched() {
        Instant old = now.minus(Duration.ofHours(1));
        Payment held = new Payment("PAY-2", 1L, 1L,
                new BigDecimal("50.00"), new BigDecimal("1.00"));
        held.moveTo(PaymentStatus.FUNDS_HELD, old);
        repository.save(held);

        Payment completed = sentPayment("PAY-3", old);
        completed.moveTo(PaymentStatus.COMPLETED, old);

        int moved = service.markStalePaymentsUnknown();

        assertEquals(0, moved);
        assertEquals(PaymentStatus.FUNDS_HELD, held.getStatus());
        assertEquals(PaymentStatus.COMPLETED, completed.getStatus());
    }
    
    @Test
    void movingAPaymentToUnknownPublishesPaymentUnknown() {
        FakePaymentEventPublisher publisher = new FakePaymentEventPublisher();
        PaymentTimeoutService withEvents = new PaymentTimeoutService(
                repository, new MutableClock(now), Duration.ofMinutes(5),
                new PaymentEventDispatcher(publisher, new MutableClock(now)));
        sentPayment("PAY-9", now.minus(Duration.ofMinutes(6)));

        withEvents.markStalePaymentsUnknown();

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentUnknown.class, publisher.published.get(0));
    }
}