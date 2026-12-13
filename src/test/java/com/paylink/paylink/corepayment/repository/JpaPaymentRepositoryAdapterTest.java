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
        return new Payment("PAY-" + UUID.randomUUID(), walletId, 1L,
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

    private Payment paymentOf(Long walletId, String amount) {
        return new Payment("PAY-" + UUID.randomUUID(), walletId, 1L,
                new BigDecimal(amount), new BigDecimal("2.50"));
    }

    @Test
    void sumsOnlyThePaymentsThatCountTowardTheDailyLimit() {
        Long wallet = 987654325L;

        Payment completed = paymentOf(wallet, "100.00");
        completed.moveTo(PaymentStatus.FUNDS_HELD);
        completed.moveTo(PaymentStatus.SENT_TO_BILLER);
        completed.moveTo(PaymentStatus.COMPLETED);

        Payment held = paymentOf(wallet, "200.00");
        held.moveTo(PaymentStatus.FUNDS_HELD);

        Payment rejected = paymentOf(wallet, "300.00");
        rejected.moveTo(PaymentStatus.REJECTED);

        Payment refunded = paymentOf(wallet, "400.00");
        refunded.moveTo(PaymentStatus.FUNDS_HELD);
        refunded.moveTo(PaymentStatus.SENT_TO_BILLER);
        refunded.moveTo(PaymentStatus.FAILED);
        refunded.moveTo(PaymentStatus.REFUNDED);

        adapter.save(completed);
        adapter.save(held);
        adapter.save(rejected);
        adapter.save(refunded);
        entityManager.flush();

        BigDecimal total = adapter.totalCountedAmountSince(wallet, Instant.now().minusSeconds(60));

        assertEquals(0, new BigDecimal("300.00").compareTo(total));
    }

    @Test
    void totalIsZeroWhenTheWalletHasNoPayments() {
        BigDecimal total = adapter.totalCountedAmountSince(987654326L, Instant.now().minusSeconds(60));

        assertEquals(0, BigDecimal.ZERO.compareTo(total));
    }

    @Test
    void findsAPaymentByCustomerAndIdempotencyKey() {
        String key = "KEY-" + UUID.randomUUID();
        Payment payment = newPayment(1L);
        payment.attachIdempotency(key, "abc123");
        adapter.save(payment);
        flushAndClear();

        Payment found = adapter.findByCustomerIdAndIdempotencyKey(1L, key).orElseThrow();

        assertEquals(payment.getPaymentReference(), found.getPaymentReference());
        assertEquals("abc123", found.getRequestFingerprint());
    }

    @Test
    void findsStalePaymentsByStatus() {
        Instant old = Instant.now().minusSeconds(3600);
        Payment stale = newPayment(1L);
        stale.moveTo(PaymentStatus.FUNDS_HELD, old);
        stale.moveTo(PaymentStatus.SENT_TO_BILLER, old);
        adapter.save(stale);
        flushAndClear();

        java.util.List<Payment> found = adapter.findStaleByStatus(
                PaymentStatus.SENT_TO_BILLER, Instant.now().minusSeconds(60));

        assertTrue(found.stream()
                .anyMatch(p -> p.getPaymentReference().equals(stale.getPaymentReference())));
    }
}