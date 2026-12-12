package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryPaymentRepository implements PaymentRepository {

    private final Map<String, Payment> byReference = new HashMap<>();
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
}