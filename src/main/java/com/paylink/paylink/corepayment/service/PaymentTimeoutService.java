package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@org.springframework.transaction.annotation.Transactional
public class PaymentTimeoutService {

    private final PaymentRepository repository;
    private final Clock clock;
    private final Duration timeout;
    private final PaymentEventDispatcher events;

    public PaymentTimeoutService(PaymentRepository repository, Clock clock, Duration timeout) {
        this(repository, clock, timeout, PaymentEventDispatcher.none());
    }

    public PaymentTimeoutService(PaymentRepository repository, Clock clock, Duration timeout,
                                PaymentEventDispatcher events) {
        this.repository = repository;
        this.clock = clock;
        this.timeout = timeout;
        this.events = events;
    }

    public int markStalePaymentsUnknown() {
        Instant now = clock.instant();
        List<Payment> stale = repository.findStaleByStatus(
                PaymentStatus.SENT_TO_BILLER, now.minus(timeout));
        for (Payment payment : stale) {
            payment.moveTo(PaymentStatus.UNKNOWN, now);
            repository.save(payment);
            events.publishOutcomeOf(payment);
        }
        return stale.size();
    }
}