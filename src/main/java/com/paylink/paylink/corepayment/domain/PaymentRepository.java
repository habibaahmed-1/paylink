package com.paylink.paylink.corepayment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository {

    Payment save(Payment payment);

    Optional<Payment> findByPaymentReference(String paymentReference);

    Optional<Payment> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);

    java.util.List<Payment> findByWalletIdNewestFirst(Long walletId);

    List<Payment> findStaleByStatus(PaymentStatus status, Instant changedBefore);
}