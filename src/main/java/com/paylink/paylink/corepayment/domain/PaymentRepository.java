package com.paylink.paylink.corepayment.domain;

import java.util.Optional;

public interface PaymentRepository {

    Payment save(Payment payment);

    Optional<Payment> findByPaymentReference(String paymentReference);

    Optional<Payment> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);

    java.util.List<Payment> findByWalletIdNewestFirst(Long walletId);
}