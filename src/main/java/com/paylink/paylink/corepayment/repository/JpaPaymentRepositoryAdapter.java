package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentActivityReader;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentVolumeReader;
import com.paylink.paylink.corepayment.domain.PaymentStatus;

import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.math.BigDecimal;
import java.util.Arrays;

@Repository
public class JpaPaymentRepositoryAdapter implements PaymentRepository, PaymentActivityReader, PaymentVolumeReader {

    private final SpringDataPaymentRepository jpa;

    public JpaPaymentRepositoryAdapter(SpringDataPaymentRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Payment save(Payment payment) {
        return jpa.save(payment);
    }

    @Override
    public Optional<Payment> findByPaymentReference(String paymentReference) {
        return jpa.findByPaymentReference(paymentReference);
    }

    @Override
    public int countPaymentsSince(Long walletId, Instant since) {
        return (int) jpa.countByWalletIdAndCreatedAtAfter(walletId, since);
    }

    @Override
    public java.util.List<Payment> findByWalletIdNewestFirst(Long walletId) {
        return jpa.findByWalletIdOrderByCreatedAtDescIdDesc(walletId);
    }

    @Override
    public BigDecimal totalCountedAmountSince(Long walletId, Instant since) {
        var counted = Arrays.stream(PaymentStatus.values())
                .filter(PaymentStatus::countsTowardDailyLimit)
                .toList();
        BigDecimal total = jpa.sumAmountSince(walletId, since, counted);
        return total == null ? BigDecimal.ZERO : total;
    }

    @Override
    public Optional<Payment> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey) {
        return jpa.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
    }

    @Override
    public java.util.List<Payment> findStaleByStatus(PaymentStatus status, Instant changedBefore) {
        return jpa.findByStatusAndStatusChangedAtBefore(status, changedBefore);
    }
}