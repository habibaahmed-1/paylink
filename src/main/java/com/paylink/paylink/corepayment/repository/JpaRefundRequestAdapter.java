package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundRequestRepository;
import com.paylink.paylink.corepayment.domain.RefundStatus;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaRefundRequestAdapter implements RefundRequestRepository {

    private final SpringDataRefundRequestRepository jpa;

    public JpaRefundRequestAdapter(SpringDataRefundRequestRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public RefundRequest save(RefundRequest request) {
        return jpa.saveAndFlush(request);
    }

    @Override
    public Optional<RefundRequest> findByRefundReference(String refundReference) {
        return jpa.findByRefundReference(refundReference);
    }

    @Override
    public Optional<RefundRequest> findActiveByPaymentReference(String paymentReference) {
        return jpa.findFirstByPaymentReferenceAndStatusIn(
                paymentReference, List.of(RefundStatus.PENDING, RefundStatus.APPROVED));
    }
}