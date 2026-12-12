package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

public class PaymentService {

    private final FeePort feePort;
    private final WalletPort walletPort;
    private final PaymentRepository repository;
    private final PaymentChecksService checksService;
    private final Function<UUID, BillerAdapter> adapterForService;
    private final Supplier<String> referenceSupplier;

    public PaymentService(FeePort feePort,
                          WalletPort walletPort,
                          PaymentRepository repository,
                          PaymentChecksService checksService,
                          Function<UUID, BillerAdapter> adapterForService,
                          Supplier<String> referenceSupplier) {
        this.feePort = feePort;
        this.walletPort = walletPort;
        this.repository = repository;
        this.checksService = checksService;
        this.adapterForService = adapterForService;
        this.referenceSupplier = referenceSupplier;
    }

    public InitiatePaymentResult initiatePayment(InitiatePaymentCommand command) {
        BigDecimal fee = feePort.calculateFee(command.serviceId(), command.amount());
        Payment payment = new Payment(
                referenceSupplier.get(), command.walletId(), command.amount(), fee);

        CheckResult check = checksService.checkFraudRules(payment);
        if (!check.passed()) {
            payment.moveTo(PaymentStatus.REJECTED);
            repository.save(payment);
            return InitiatePaymentResult.rejected(payment, check.reasonCode());
        }

        boolean held = walletPort.holdFunds(
                payment.getWalletId(), payment.totalToHold(), payment.getPaymentReference());
        if (!held) {
            payment.moveTo(PaymentStatus.REJECTED);
            repository.save(payment);
            return InitiatePaymentResult.rejected(payment, "INSUFFICIENT_FUNDS");
        }

        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        repository.save(payment);

        BillerAdapter adapter = adapterForService.apply(command.serviceId());
        BillerOutcome outcome = adapter.submitPayment(new BillerPayment(
                payment.getPaymentReference(),
                command.billerAccountRef(),
                command.amount(),
                command.fields()));

        InitiatePaymentResult result = applyOutcome(payment, outcome);
        repository.save(payment);
        return result;
    }

    private InitiatePaymentResult applyOutcome(Payment payment, BillerOutcome outcome) {
        return switch (outcome.kind()) {
            case CONFIRMED -> complete(payment);
            case REFUSED -> failAndRefund(payment, outcome);
            case PENDING -> InitiatePaymentResult.accepted(payment);
            case TIMEOUT, TRANSPORT_ERROR -> markUnknown(payment);
        };
    }

    private InitiatePaymentResult complete(Payment payment) {
        payment.moveTo(PaymentStatus.COMPLETED);
        walletPort.captureHeldFunds(payment.getPaymentReference());
        return InitiatePaymentResult.accepted(payment);
    }

    private InitiatePaymentResult failAndRefund(Payment payment, BillerOutcome outcome) {
        payment.moveTo(PaymentStatus.FAILED);
        if (walletPort.releaseHeldFunds(payment.getPaymentReference())) {
            payment.moveTo(PaymentStatus.REFUNDED);
        }
        return InitiatePaymentResult.rejected(payment, outcome.reasonCode());
    }

    private InitiatePaymentResult markUnknown(Payment payment) {
        payment.moveTo(PaymentStatus.UNKNOWN);
        return InitiatePaymentResult.accepted(payment);
    }
}