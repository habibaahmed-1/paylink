package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.Collection;

import java.time.Instant;
import java.util.Optional;

public interface SpringDataPaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByPaymentReference(String paymentReference);

    long countByWalletIdAndCreatedAtAfter(Long walletId, Instant since);

    java.util.List<Payment> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId);

    @Query("select sum(p.amount) from Payment p "
            + "where p.walletId = :walletId and p.createdAt >= :since and p.status in :statuses")
    BigDecimal sumAmountSince(@Param("walletId") Long walletId,
                            @Param("since") Instant since,
            @Param("statuses") Collection<PaymentStatus> statuses);
                            
    Optional<Payment> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);
}