package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentQueryServiceTest {

    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentQueryService service = new PaymentQueryService(repository);

    private Payment store(String reference, Long walletId) {
        Payment payment = new Payment(reference, walletId, 1L,
                new BigDecimal("100.00"), new BigDecimal("2.50"));
        repository.save(payment);
        return payment;
    }

    @Test
    void returnsThePaymentForAKnownReference() {
        store("PAY-1", 1L);

        assertEquals("PAY-1", service.getPaymentStatus("PAY-1").orElseThrow().getPaymentReference());
    }

    @Test
    void returnsEmptyForAnUnknownReference() {
        assertTrue(service.getPaymentStatus("PAY-404").isEmpty());
    }

    @Test
    void historyIsNewestFirstAndOnlyForThatWallet() {
        store("PAY-1", 1L);
        store("PAY-2", 2L);
        store("PAY-3", 1L);

        List<Payment> history = service.getPaymentHistory(1L);

        assertEquals(2, history.size());
        assertEquals("PAY-3", history.get(0).getPaymentReference());
        assertEquals("PAY-1", history.get(1).getPaymentReference());
    }
}