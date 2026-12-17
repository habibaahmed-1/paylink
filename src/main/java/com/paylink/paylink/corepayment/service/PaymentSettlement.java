package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.shared.contracts.WalletPort;

public class PaymentSettlement {

    private final WalletPort walletPort;

    public PaymentSettlement(WalletPort walletPort) {
        this.walletPort = walletPort;
    }

    public void complete(Payment payment) {
        payment.moveTo(PaymentStatus.COMPLETED);
        walletPort.captureHeldFunds(payment.getPaymentReference());
        if (payment.getAgentCommission().signum() > 0 && payment.getAgentWalletId() != null) {
            walletPort.creditWallet(
                    payment.getAgentWalletId(),
                    payment.getAgentCommission(),
                    "COMM-" + payment.getPaymentReference());
        }
    }

    public void failAndRefund(Payment payment) {
        payment.moveTo(PaymentStatus.FAILED);
        if (walletPort.releaseHeldFunds(payment.getPaymentReference())) {
            payment.moveTo(PaymentStatus.REFUNDED);
        }
    }

    public void markUnknown(Payment payment) {
        payment.moveTo(PaymentStatus.UNKNOWN);
    }
}