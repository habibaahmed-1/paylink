package com.paylink.paylink.corepayment.domain;

import java.math.BigDecimal;

public class Payment {
    private final BigDecimal amount;
    private final BigDecimal fee;
    private final Long walletId;
    private final String paymentReference;
    private PaymentStatus status = PaymentStatus.INITIATED;

    public Payment(String paymentReference, Long walletId, BigDecimal amount, BigDecimal fee) {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new IllegalArgumentException("Payment reference is required");
        }
        if (walletId == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        if (fee == null || fee.signum() < 0) {
            throw new IllegalArgumentException("Fee must not be negative");
        }
        this.paymentReference = paymentReference;
        this.walletId = walletId;
        this.amount = amount;
        this.fee = fee;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public Long getWalletId() {
        return walletId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public BigDecimal totalToHold() {
        return amount.add(fee);
    }

    public void moveTo(PaymentStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(
                    "Cannot move payment from " + status + " to " + next);
        }
        this.status = next;
    }
}
