package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;

public class InMemoryPaymentRepository implements PaymentRepository {

    private final Map<String, Payment> byReference = new LinkedHashMap<>();
    public int saveCalls = 0;

    @Override
    public Payment save(Payment payment) {
        saveCalls++;
        byReference.put(payment.getPaymentReference(), payment);
        return payment;
    }

    @Override
    public Optional<Payment> findByPaymentReference(String paymentReference) {
        return Optional.ofNullable(byReference.get(paymentReference));
    }

    @Override
    public List<Payment> findByWalletIdNewestFirst(Long walletId) {
        List<Payment> result = new ArrayList<>();
        for (Payment payment : byReference.values()) {
            if (payment.getWalletId().equals(walletId)) {
                result.add(payment);
            }
        }
        Collections.reverse(result);
        return result;
    }

    @Override
    public Optional<Payment> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey) {
        for (Payment payment : byReference.values()) {
            if (payment.getCustomerId().equals(customerId)
                    && idempotencyKey.equals(payment.getIdempotencyKey())) {
                return Optional.of(payment);
            }
        }
        return Optional.empty();
    }
}