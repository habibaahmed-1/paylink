package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class JpaPaymentRepositoryAdapterTest {

    @Autowired
    private JpaPaymentRepositoryAdapter adapter;

    @Autowired
    private EntityManager entityManager;

    private Payment newPayment(Long walletId) {
        return new Payment("PAY-" + UUID.randomUUID(), walletId,
                new BigDecimal("350.00"), new BigDecimal("2.50"));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void savesAndFindsAPaymentByReference() {
        Payment payment = newPayment(1L);
        adapter.save(payment);
        flushAndClear();

        Payment found = adapter.findByPaymentReference(payment.getPaymentReference()).orElseThrow();

        assertEquals(1L, found.getWalletId());
        assertEquals(0, new BigDecimal("350.00").compareTo(found.getAmount()));
        assertEquals(0, new BigDecimal("2.50").compareTo(found.getFee()));
        assertEquals(PaymentStatus.INITIATED, found.getStatus());
    }

    @Test
    void persistsStatusChanges() {
        Payment payment = newPayment(1L);
        adapter.save(payment);
        flushAndClear();

        Payment loaded = adapter.findByPaymentReference(payment.getPaymentReference()).orElseThrow();
        loaded.moveTo(PaymentStatus.FUNDS_HELD);
        adapter.save(loaded);
        flushAndClear();

        Payment reloaded = adapter.findByPaymentReference(payment.getPaymentReference()).orElseThrow();
        assertEquals(PaymentStatus.FUNDS_HELD, reloaded.getStatus());
    }

    @Test
    void returnsEmptyForAnUnknownReference() {
        assertTrue(adapter.findByPaymentReference("PAY-DOES-NOT-EXIST").isEmpty());
    }

    @Test
    void countsOnlyRecentPaymentsOfTheSameWallet() {
        Long wallet = 987654321L;
        adapter.save(newPayment(wallet));
        adapter.save(newPayment(wallet));
        adapter.save(newPayment(wallet));
        adapter.save(newPayment(987654322L));
        entityManager.flush();

        assertEquals(3, adapter.countPaymentsSince(wallet, Instant.now().minusSeconds(60)));
        assertEquals(0, adapter.countPaymentsSince(wallet, Instant.now().plusSeconds(60)));
    }

    @Test
    void historyIsNewestFirstForTheWallet() {
        Long wallet = 987654323L;
        Payment first = newPayment(wallet);
        Payment second = newPayment(wallet);
        adapter.save(first);
        adapter.save(second);
        adapter.save(newPayment(987654324L));
        flushAndClear();

        java.util.List<Payment> history = adapter.findByWalletIdNewestFirst(wallet);

        assertEquals(2, history.size());
        assertEquals(second.getPaymentReference(), history.get(0).getPaymentReference());
        assertEquals(first.getPaymentReference(), history.get(1).getPaymentReference());
    }
}