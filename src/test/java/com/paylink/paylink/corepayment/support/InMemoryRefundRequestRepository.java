package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundRequestRepository;
import com.paylink.paylink.corepayment.domain.RefundStatus;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryRefundRequestRepository implements RefundRequestRepository {

    private final Map<String, RefundRequest> byReference = new LinkedHashMap<>();

    @Override
    public RefundRequest save(RefundRequest request) {
        byReference.put(request.getRefundReference(), request);
        return request;
    }

    @Override
    public Optional<RefundRequest> findByRefundReference(String refundReference) {
        return Optional.ofNullable(byReference.get(refundReference));
    }

    @Override
    public Optional<RefundRequest> findActiveByPaymentReference(String paymentReference) {
        return byReference.values().stream()
                .filter(r -> r.getPaymentReference().equals(paymentReference))
                .filter(r -> r.getStatus() == RefundStatus.PENDING
                        || r.getStatus() == RefundStatus.APPROVED)
                .findFirst();
    }
}