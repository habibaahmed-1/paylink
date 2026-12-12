package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.math.BigDecimal;
import java.util.function.Supplier;

public class PaymentService {

    private final FeePort feePort;
    private final WalletPort walletPort;
    private final PaymentChecksService checksService;
    private final Supplier<String> referenceSupplier;

    public PaymentService(FeePort feePort,
                          WalletPort walletPort,
                          PaymentChecksService checksService,
                          Supplier<String> referenceSupplier) {
        this.feePort = feePort;
        this.walletPort = walletPort;
        this.checksService = checksService;
        this.referenceSupplier = referenceSupplier;
    }

    public InitiatePaymentResult initiatePayment(InitiatePaymentCommand command) {
        BigDecimal fee = feePort.calculateFee(command.serviceId(), command.amount());
        Payment payment = new Payment(
                referenceSupplier.get(), command.walletId(), command.amount(), fee);

        CheckResult check = checksService.checkFraudRules(payment);
        if (!check.passed()) {
            payment.moveTo(PaymentStatus.REJECTED);
            return InitiatePaymentResult.rejected(payment, check.reasonCode());
        }

        boolean held = walletPort.holdFunds(
                payment.getWalletId(), payment.totalToHold(), payment.getPaymentReference());
        if (!held) {
            payment.moveTo(PaymentStatus.REJECTED);
            return InitiatePaymentResult.rejected(payment, "INSUFFICIENT_FUNDS");
        }

        payment.moveTo(PaymentStatus.FUNDS_HELD);
        return InitiatePaymentResult.accepted(payment);
    }
}