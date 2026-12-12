package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface SpringDataPaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByPaymentReference(String paymentReference);

    long countByWalletIdAndCreatedAtAfter(Long walletId, Instant since);

    java.util.List<Payment> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId);
}