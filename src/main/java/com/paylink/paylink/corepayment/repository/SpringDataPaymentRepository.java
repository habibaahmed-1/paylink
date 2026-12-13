package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SpringDataPaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByPaymentReference(String paymentReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from Payment p
            where p.paymentReference = :paymentReference
              and p.billerCode = :billerCode
            """)
    Optional<Payment> findForUpdateByReferenceAndBillerCode(
            @Param("paymentReference") String paymentReference,
            @Param("billerCode") String billerCode
    );

    long countByWalletIdAndCreatedAtAfter(Long walletId, Instant since);

    List<Payment> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId);

    @Query("select sum(p.amount) from Payment p "
            + "where p.walletId = :walletId and p.createdAt >= :since and p.status in :statuses")
    BigDecimal sumAmountSince(
            @Param("walletId") Long walletId,
            @Param("since") Instant since,
            @Param("statuses") Collection<PaymentStatus> statuses
    );

    Optional<Payment> findByCustomerIdAndIdempotencyKey(
            Long customerId, String idempotencyKey
    );

    java.util.List<Payment> findByStatusAndStatusChangedAtBefore(PaymentStatus status, Instant before);
}