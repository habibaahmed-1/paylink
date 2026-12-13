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
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;

import java.math.BigDecimal;
import java.util.Optional;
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
    private final PaymentSettlement settlement;
    private final PaymentEventDispatcher events;

    public PaymentService(FeePort feePort,
        WalletPort walletPort,
        PaymentRepository repository,
        PaymentChecksService checksService,
        Function<UUID, BillerAdapter> adapterForService,
        Supplier<String> referenceSupplier) {
        this(feePort, walletPort, repository, checksService, adapterForService,
                referenceSupplier, PaymentEventDispatcher.none());
    }

    public PaymentService(FeePort feePort,
            WalletPort walletPort,
            PaymentRepository repository,
            PaymentChecksService checksService,
            Function<UUID, BillerAdapter> adapterForService,
            Supplier<String> referenceSupplier,
            PaymentEventDispatcher events) {
        this.feePort = feePort;
        this.walletPort = walletPort;
        this.repository = repository;
        this.checksService = checksService;
        this.adapterForService = adapterForService;
        this.referenceSupplier = referenceSupplier;
        this.settlement = new PaymentSettlement(walletPort);
        this.events = events;
    }

    public InitiatePaymentResult initiatePayment(InitiatePaymentCommand command) {
        if (command.idempotencyKey() == null || command.idempotencyKey().isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }
        String fingerprint = RequestFingerprint.of(command);

        Optional<Payment> existing = repository.findByCustomerIdAndIdempotencyKey(
                command.customerId(), command.idempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        BigDecimal fee = feePort.calculateFee(command.serviceId(), command.amount());
        Payment payment = new Payment(
                referenceSupplier.get(), command.walletId(), command.customerId(),
                command.amount(), fee);
        payment.attachIdempotency(command.idempotencyKey(), fingerprint);

        CheckResult check = checksService.checkFraudRules(payment);
        if (!check.passed()) {
            return reject(payment, check.reasonCode());
        }

        BillerAdapter adapter;
        try {
            adapter = adapterForService.apply(command.serviceId());
        } catch (ServiceDisabledException disabled) {
            return reject(payment, "SERVICE_DISABLED");
        }
        payment.assignBillerCode(adapter.billerCode());

        boolean held = walletPort.holdFunds(
                payment.getWalletId(), payment.totalToHold(), payment.getPaymentReference());
        if (!held) {
            return reject(payment, "INSUFFICIENT_FUNDS");
        }

        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        repository.save(payment);

        BillerOutcome outcome = adapter.submitPayment(new BillerPayment(
                payment.getPaymentReference(),
                command.billerAccountRef(),
                command.amount(),
                command.fields()));

        InitiatePaymentResult result = applyOutcome(payment, outcome);

        // A callback may already have settled the payment while submission was in
        // flight.
        if (outcome.kind() != BillerOutcome.Kind.PENDING) {
            repository.save(payment);
        }
        events.publishOutcomeOf(payment);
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
        settlement.complete(payment);
        return InitiatePaymentResult.accepted(payment);
    }

    private InitiatePaymentResult failAndRefund(Payment payment, BillerOutcome outcome) {
        settlement.failAndRefund(payment);
        payment.recordReason(outcome.reasonCode());
        return InitiatePaymentResult.rejected(payment, outcome.reasonCode());
    }

    private InitiatePaymentResult markUnknown(Payment payment) {
        settlement.markUnknown(payment);
        return InitiatePaymentResult.accepted(payment);
    }

    private InitiatePaymentResult replay(Payment existing, String fingerprint) {
        if (!fingerprint.equals(existing.getRequestFingerprint())) {
            return InitiatePaymentResult.rejected(existing, "DUPLICATE_CONFLICT");
        }
        return new InitiatePaymentResult(existing, existing.getReasonCode());
    }

    private InitiatePaymentResult reject(Payment payment, String reasonCode) {
        payment.moveTo(PaymentStatus.REJECTED);
        payment.recordReason(reasonCode);
        repository.save(payment);
        return InitiatePaymentResult.rejected(payment, reasonCode);
    }
}