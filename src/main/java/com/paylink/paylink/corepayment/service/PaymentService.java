package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.WalletPort;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import org.springframework.transaction.support.TransactionOperations;

import com.paylink.paylink.integration.service.PaymentNotificationRegistration;

import java.math.BigDecimal;
import java.time.Instant;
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
    private final PaymentRecheckScheduleRepository schedules;
    private final TransactionOperations transactions;
    private final PaymentSettlement settlement;
    private final PaymentNotificationRegistration notificationRegistration;

    public PaymentService(
            FeePort feePort,
            WalletPort walletPort,
            PaymentRepository repository,
            PaymentChecksService checksService,
            Function<UUID, BillerAdapter> adapterForService,
            Supplier<String> referenceSupplier,
            PaymentRecheckScheduleRepository schedules,
            TransactionOperations transactions,
            PaymentNotificationRegistration notificationRegistration
    ) {
        this.feePort = feePort;
        this.walletPort = walletPort;
        this.repository = repository;
        this.checksService = checksService;
        this.adapterForService = adapterForService;
        this.referenceSupplier = referenceSupplier;
        this.schedules = schedules;
        this.transactions = transactions;
        this.notificationRegistration = notificationRegistration;
        this.settlement = new PaymentSettlement(walletPort);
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
                referenceSupplier.get(),
                command.walletId(),
                command.customerId(),
                command.amount(),
                fee
        );
        if (command.agentInitiated()) {
            BigDecimal commission = feePort.calculateCommission(command.serviceId(), fee);
            Long targetAgentWallet = command.agentWalletId() != null
                    ? command.agentWalletId()
                    : command.walletId();
            payment.assignAgentCommission(commission, targetAgentWallet);
        }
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
        String billerCode = adapter.billerCode();
        payment.assignBillerCode(billerCode);

        InitiatePaymentResult prepared = transactions.execute(
                transaction -> prepareForSubmission(payment, command));

        if (!prepared.isAccepted()) {
            return prepared;
        }

        BillerOutcome outcome = adapter.submitPayment(new BillerPayment(
                payment.getPaymentReference(),
                command.billerAccountRef(),
                command.amount(),
                command.fields()
        ));
        Instant answeredAt = Instant.now();

        return transactions.execute(transaction ->
                recordSubmissionOutcome(payment.getPaymentReference(), billerCode, outcome, answeredAt));
    }

    private InitiatePaymentResult prepareForSubmission(Payment payment, InitiatePaymentCommand command) {
        boolean held = walletPort.holdFunds(
                payment.getWalletId(), payment.totalToHold(), payment.getPaymentReference());

        if (!held) {
            return reject(payment, "INSUFFICIENT_FUNDS");
        }

        payment.moveTo(PaymentStatus.FUNDS_HELD);
        payment.moveTo(PaymentStatus.SENT_TO_BILLER);
        return InitiatePaymentResult.accepted(notificationRegistration.saveWithRecipient(
                payment, command.notificationRecipient()));
    }

    private InitiatePaymentResult recordSubmissionOutcome(
            String reference,
            String billerCode,
            BillerOutcome outcome,
            Instant answeredAt
    ) {
        PaymentStatus currentStatus = schedules.lockPaymentStatus(reference);
        Payment payment = repository.findByPaymentReference(reference).orElseThrow();

        if (currentStatus != PaymentStatus.SENT_TO_BILLER) {
            return new InitiatePaymentResult(payment, payment.getReasonCode());
        }

        return notificationRegistration.recordOutcome(payment, () -> switch (outcome.kind()) {
            case CONFIRMED -> {
                settlement.complete(payment);
                yield InitiatePaymentResult.accepted(payment);
            }
            case REFUSED -> {
                settlement.failAndRefund(payment);
                payment.recordReason(outcome.reasonCode());
                yield InitiatePaymentResult.rejected(payment, outcome.reasonCode());
            }
            case PENDING -> {
                if ("TOPUP_NET".equals(billerCode)) {
                    schedules.scheduleAcceptedTopUp(reference, answeredAt);
                }
                yield InitiatePaymentResult.accepted(payment);
            }
            case TIMEOUT, TRANSPORT_ERROR -> {
                settlement.markUnknown(payment);
                schedules.scheduleUnknownPayment(reference, billerCode, answeredAt);
                yield InitiatePaymentResult.accepted(payment);
            }
        });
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