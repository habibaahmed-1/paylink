package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;

public interface SpringDataRefundRequestRepository extends JpaRepository<RefundRequest, Long> {

    Optional<RefundRequest> findByRefundReference(String refundReference);

    Optional<RefundRequest> findFirstByPaymentReferenceAndStatusIn(
            String paymentReference, Collection<RefundStatus> statuses);
}