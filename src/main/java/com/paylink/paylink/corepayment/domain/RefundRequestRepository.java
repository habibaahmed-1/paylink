package com.paylink.paylink.corepayment.domain;

import java.util.Optional;

public interface RefundRequestRepository {

    RefundRequest save(RefundRequest request);

    Optional<RefundRequest> findByRefundReference(String refundReference);

    Optional<RefundRequest> findActiveByPaymentReference(String paymentReference);
}