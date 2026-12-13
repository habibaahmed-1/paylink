package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentSummaryTest {

    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentQueryService service = new PaymentQueryService(repository);

    private void save(String reference, long customerId, String amount, PaymentStatus... path) {
        Payment payment = new Payment(reference, 1L, customerId, new BigDecimal(amount), new BigDecimal("2.50"));
        for (PaymentStatus next : path) {
            payment.moveTo(next);
        }
        repository.save(payment);
    }

    @Test
    void countsPaymentsByOutcomeAndSumsOnlyCompletedOnes() {
        save("P1", 7L, "100.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);
        save("P2", 7L, "50.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);
        save("P3", 7L, "70.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN);
        save("P4", 7L, "30.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
                PaymentStatus.FAILED, PaymentStatus.REFUNDED);
        save("P5", 7L, "20.00", PaymentStatus.REJECTED);

        PaymentSummary summary = service.getPaymentSummary(1L, 7L);

        assertEquals(5, summary.totalCount());
        assertEquals(2, summary.completedCount());
        assertEquals(0, new BigDecimal("150.00").compareTo(summary.completedAmount()));
        assertEquals(1, summary.inProgressCount());
        assertEquals(1, summary.failedCount());
        assertEquals(1, summary.rejectedCount());
    }

    @Test
    void ignoresPaymentsOfOtherCustomers() {
        save("P1", 7L, "100.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);
        save("P2", 9L, "999.00", PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);

        PaymentSummary summary = service.getPaymentSummary(1L, 7L);

        assertEquals(1, summary.totalCount());
        assertEquals(0, new BigDecimal("100.00").compareTo(summary.completedAmount()));
    }

    @Test
    void aWalletWithoutPaymentsHasAnEmptySummary() {
        PaymentSummary summary = service.getPaymentSummary(1L, 7L);

        assertEquals(0, summary.totalCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.completedAmount()));
    }
}