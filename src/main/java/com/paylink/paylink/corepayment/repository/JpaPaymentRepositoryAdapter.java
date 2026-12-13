package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentActivityReader;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public class JpaPaymentRepositoryAdapter implements PaymentRepository, PaymentActivityReader {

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
}