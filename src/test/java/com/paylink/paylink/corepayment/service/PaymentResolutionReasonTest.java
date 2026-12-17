package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentResolutionReasonTest {

    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentResolutionService service =
            new PaymentResolutionService(repository, new FakeWalletPort());

    @Test
    void aRefusedCallbackRecordsTheBillerReason() {
        Payment payment = new Payment("PAY-1", 1L, 1L, new BigDecimal("100.00"), new BigDecimal("1.00"));
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        repository.save(payment);

        service.receiveConfirmedOutcome("PAY-1",
                new BillerOutcome(BillerOutcome.Kind.REFUSED, null, "OVERPAYMENT", null));

        assertEquals("OVERPAYMENT", repository.findByPaymentReference("PAY-1").orElseThrow().getReasonCode());
    }
}