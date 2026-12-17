package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import com.paylink.paylink.shared.contracts.WalletPort;
import com.paylink.paylink.shared.events.PaymentOutcomeNotification.Rechecked;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentRecheckSettlement {

    public enum Result {
        STOP_CHECKING,
        STILL_UNKNOWN
    }

    private final EntityManager entityManager;
    private final ObjectProvider<WalletPort> wallets;
    private final PaymentAuditService audit;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public PaymentRecheckSettlement(
            EntityManager entityManager,
            ObjectProvider<WalletPort> wallets,
            PaymentAuditService audit,
            JdbcTemplate jdbc,
            ApplicationEventPublisher events
    ) {
        this.entityManager = entityManager;
        this.wallets = wallets;
        this.audit = audit;
        this.jdbc = jdbc;
        this.events = events;
    }

    public boolean markUnknownAfterCallbackDeadline(String reference) {
        int changed = jdbc.update("""
                UPDATE payments
                SET status = 'UNKNOWN'
                WHERE payment_reference = ? AND status = 'SENT_TO_BILLER'
                """, reference);

        if (changed == 0) {
            return false;
        }

        events.publishEvent(new Rechecked(reference, PaymentStatus.UNKNOWN, null));
        return true;
    }

    public Result apply(String paymentReference, BillerOutcome outcome) {
        return settleUnknown(
                paymentReference,
                outcome,
                "Biller confirmed payment during status check",
                "Biller refused payment during status check"
        );
    }

    public Result applyReconciliation(String paymentReference, BillerOutcome outcome) {
        return settleUnknown(
                paymentReference,
                outcome,
                "Daily settlement file confirmed receipt of payment",
                "Complete daily settlement file confirmed non-receipt of payment"
        );
    }

    private Result settleUnknown(
            String paymentReference,
            BillerOutcome outcome,
            String captureReason,
            String releaseReason
    ) {
        Payment payment = entityManager.createQuery("""
                        select p from Payment p
                        where p.paymentReference = :reference
                        """, Payment.class)
                .setParameter("reference", paymentReference)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getSingleResult();

        // The report or runner may already have loaded this payment.
        // Refresh under the lock before deciding whether to move funds.
        entityManager.refresh(payment, LockModeType.PESSIMISTIC_WRITE);

        if (payment.getStatus() != PaymentStatus.UNKNOWN) {
            return Result.STOP_CHECKING;
        }

        return switch (outcome.kind()) {
            case CONFIRMED -> {
                if (!wallets.getObject().captureHeldFunds(paymentReference)) {
                    throw new IllegalStateException(
                            "Could not capture hold for " + paymentReference);
                }

                payment.moveTo(PaymentStatus.COMPLETED);
                if (payment.getAgentCommission().signum() > 0 && payment.getAgentWalletId() != null) {
                    wallets.getObject().creditWallet(
                            payment.getAgentWalletId(),
                            payment.getAgentCommission(),
                            "COMM-" + paymentReference);
                }
                recordMovement(payment, "CAPTURE", captureReason);
                events.publishEvent(
                        new Rechecked(paymentReference, PaymentStatus.COMPLETED, null));
                yield Result.STOP_CHECKING;
            }

            case REFUSED -> {
                if (!wallets.getObject().releaseHeldFunds(paymentReference)) {
                    throw new IllegalStateException(
                            "Could not release hold for " + paymentReference);
                }

                payment.recordReason(outcome.reasonCode());
                payment.moveTo(PaymentStatus.FAILED);
                payment.moveTo(PaymentStatus.REFUNDED);
                recordMovement(payment, "RELEASE", releaseReason);

                String reason = outcome.reasonMessage();
                if (reason == null || reason.isBlank()) {
                    reason = outcome.reasonCode();
                }

                events.publishEvent(
                        new Rechecked(paymentReference, PaymentStatus.FAILED, reason));
                yield Result.STOP_CHECKING;
            }

            case PENDING, TIMEOUT, TRANSPORT_ERROR -> Result.STILL_UNKNOWN;
        };
    }

    private void recordMovement(Payment payment, String action, String reason) {
        audit.recordMoneyMovement(
                action,
                "SYSTEM",
                payment.getWalletId(),
                payment.getPaymentReference(),
                payment.totalToHold(),
                reason
        );
    }
}