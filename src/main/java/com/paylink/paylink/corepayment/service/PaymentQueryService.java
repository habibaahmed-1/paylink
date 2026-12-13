package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.math.BigDecimal;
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

    public PaymentSummary getPaymentSummary(Long walletId, Long customerId) {
        int total = 0;
        int completed = 0;
        int inProgress = 0;
        int failed = 0;
        int rejected = 0;
        BigDecimal completedAmount = BigDecimal.ZERO;

        for (Payment payment : repository.findByWalletIdNewestFirst(walletId)) {
            if (!customerId.equals(payment.getCustomerId())) {
                continue;
            }
            total++;
            switch (payment.getStatus()) {
                case COMPLETED -> {
                    completed++;
                    completedAmount = completedAmount.add(payment.getAmount());
                }
                case FAILED, REFUNDED -> failed++;
                case REJECTED -> rejected++;
                default -> inProgress++;
            }
        }
        return new PaymentSummary(walletId, total, completed, completedAmount, inProgress, failed, rejected);
    }
}