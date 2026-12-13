package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import com.paylink.paylink.corepayment.support.FakeFeePort;
import com.paylink.paylink.corepayment.support.FakePaymentEventPublisher;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.corepayment.support.MutableClock;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import com.paylink.paylink.shared.events.PaymentCompleted;
import com.paylink.paylink.shared.events.PaymentFailed;
import com.paylink.paylink.shared.events.PaymentUnknown;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentServiceEventsTest {

    private final FakePaymentEventPublisher publisher = new FakePaymentEventPublisher();
    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
    private final InitiatePaymentCommand command = new InitiatePaymentCommand(
            1L, 1L, "key-1", UUID.randomUUID(), "METER-1", new BigDecimal("100.00"), Map.of());

    private static BillerAdapter adapterReturning(BillerOutcome.Kind kind) {
        BillerOutcome outcome = new BillerOutcome(kind, "EXT-1",
                kind == BillerOutcome.Kind.REFUSED ? "OVERPAYMENT" : null, null);
        return new BillerAdapter() {
            public String billerCode() { return "ELECTRO_CO"; }
            public BillerBill inquire(BillerInquiry request) { throw new UnsupportedOperationException(); }
            public BillerOutcome submitPayment(BillerPayment request) { return outcome; }
            public BillerOutcome queryStatus(String paymentReference) { return outcome; }
        };
    }

    private PaymentService serviceWith(BillerOutcome.Kind kind) {
        return new PaymentService(new FakeFeePort(), new FakeWalletPort(), repository,
                new PaymentChecksService(List.of()), id -> adapterReturning(kind), () -> "PAY-1",
                new PaymentEventDispatcher(publisher, clock));
    }

    @Test
    void aCompletedPaymentPublishesPaymentCompleted() {
        serviceWith(BillerOutcome.Kind.CONFIRMED).initiatePayment(command);

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentCompleted.class, publisher.published.get(0));
    }

    @Test
    void aRefusedPaymentPublishesPaymentFailed() {
        serviceWith(BillerOutcome.Kind.REFUSED).initiatePayment(command);

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentFailed.class, publisher.published.get(0));
    }

    @Test
    void aTimedOutPaymentPublishesPaymentUnknown() {
        serviceWith(BillerOutcome.Kind.TIMEOUT).initiatePayment(command);

        assertEquals(1, publisher.published.size());
        assertInstanceOf(PaymentUnknown.class, publisher.published.get(0));
    }

    @Test
    void aPendingPaymentPublishesNothingYet() {
        serviceWith(BillerOutcome.Kind.PENDING).initiatePayment(command);

        assertTrue(publisher.published.isEmpty());
    }

    @Test
    void repeatingTheSameRequestDoesNotPublishAgain() {
        PaymentService service = serviceWith(BillerOutcome.Kind.CONFIRMED);

        service.initiatePayment(command);
        service.initiatePayment(command);

        assertEquals(1, publisher.published.size());
    }

    @Test
    void aDisabledServiceIsRejectedAndSaved() {
        PaymentService service = new PaymentService(new FakeFeePort(), new FakeWalletPort(), repository,
                new PaymentChecksService(List.of()),
                id -> { throw new ServiceDisabledException("inactive"); },
                () -> "PAY-1", new PaymentEventDispatcher(publisher, clock));

        InitiatePaymentResult result = service.initiatePayment(command);

        assertEquals("SERVICE_DISABLED", result.reasonCode());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertTrue(repository.findByPaymentReference("PAY-1").isPresent());
        assertTrue(publisher.published.isEmpty());
    }
}