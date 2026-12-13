package com.paylink.paylink.corepayment.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentTimeoutJob {

    private final PaymentTimeoutService service;

    public PaymentTimeoutJob(PaymentTimeoutService service) {
        this.service = service;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void run() {
        service.markStalePaymentsUnknown();
    }
}