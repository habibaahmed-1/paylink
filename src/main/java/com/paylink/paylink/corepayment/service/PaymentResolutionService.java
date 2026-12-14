package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.util.Optional;

@org.springframework.transaction.annotation.Transactional
public class PaymentResolutionService {

    private final PaymentRepository repository;
    private final PaymentSettlement settlement;
    private final PaymentEventDispatcher events;

    public PaymentResolutionService(PaymentRepository repository, WalletPort walletPort) {
        this(repository, walletPort, PaymentEventDispatcher.none());
    }

    public PaymentResolutionService(PaymentRepository repository, WalletPort walletPort,
                                    PaymentEventDispatcher events) {
        this.repository = repository;
        this.settlement = new PaymentSettlement(walletPort);
        this.events = events;
    }

    public ResolutionResult receiveConfirmedOutcome(String paymentReference, BillerOutcome outcome) {
        Optional<Payment> found = repository.findByPaymentReference(paymentReference);
        if (found.isEmpty()) {
            return ResolutionResult.UNKNOWN_PAYMENT;
        }

        Payment payment = found.get();
        PaymentStatus status = payment.getStatus();
        if (status != PaymentStatus.SENT_TO_BILLER && status != PaymentStatus.UNKNOWN) {
            return alreadySettled(status, outcome);
        }

        return switch (outcome.kind()) {
            case CONFIRMED -> {
                settlement.complete(payment);
                repository.save(payment);
                events.publishOutcomeOf(payment);
                yield ResolutionResult.APPLIED;
            }
            case REFUSED -> {
                settlement.failAndRefund(payment);
                if (outcome.reasonCode() != null) {
                    payment.recordReason(outcome.reasonCode());
                }
                repository.save(payment);
                events.publishOutcomeOf(payment);
                yield ResolutionResult.APPLIED;
            }
            case PENDING, TIMEOUT, TRANSPORT_ERROR -> ResolutionResult.STILL_PENDING;
        };
    }

    private ResolutionResult alreadySettled(PaymentStatus status, BillerOutcome outcome) {
        boolean sameAnswer =
                (outcome.kind() == BillerOutcome.Kind.CONFIRMED && status == PaymentStatus.COMPLETED)
                || (outcome.kind() == BillerOutcome.Kind.REFUSED
                        && (status == PaymentStatus.FAILED || status == PaymentStatus.REFUNDED));
        return sameAnswer ? ResolutionResult.DUPLICATE : ResolutionResult.IGNORED;
    }
}