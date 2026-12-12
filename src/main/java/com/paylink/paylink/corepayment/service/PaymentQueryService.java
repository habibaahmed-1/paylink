package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;

import java.util.List;
import java.util.Optional;

public class PaymentQueryService {

    private final PaymentRepository repository;

    public PaymentQueryService(PaymentRepository repository) {
        this.repository = repository;
    }

    public Optional<Payment> getPaymentStatus(String paymentReference) {
        return repository.findByPaymentReference(paymentReference);
    }

    public List<Payment> getPaymentHistory(Long walletId) {
        return repository.findByWalletIdNewestFirst(walletId);
    }
}