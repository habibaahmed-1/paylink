package com.paylink.paylink.integration.service;

import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpNetCallbackHandler;
import com.paylink.paylink.integration.ports.TopUpPaymentStore;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import com.paylink.paylink.integration.service.PaymentNotificationListener.PaymentStatusChanged;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static com.paylink.paylink.corepayment.domain.PaymentStatus.COMPLETED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.FAILED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.REFUNDED;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.SENT_TO_BILLER;
import static com.paylink.paylink.corepayment.domain.PaymentStatus.UNKNOWN;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.APPLIED;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.CONFLICT;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.DUPLICATE;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.INELIGIBLE;
import static com.paylink.paylink.integration.ports.TopUpPaymentStore.Decision.UNMATCHED;

@Service
public class TopUpNetPaymentHandler implements TopUpNetCallbackHandler {

    private final Optional<TopUpPaymentStore> payments;
    private final Optional<WalletPort> wallets;
    private final ApplicationEventPublisher events;

    public TopUpNetPaymentHandler(
            Optional<TopUpPaymentStore> payments,
            Optional<WalletPort> wallets,
            ApplicationEventPublisher events
    ) {
        this.payments = payments;
        this.wallets = wallets;
        this.events = events;
    }

    @Override
    @Transactional
    public void handle(VerifiedCallback callback) {
        var store = payments.orElseThrow(() -> unavailable("Payment store unavailable"));
        String reference = callback.paymentReference();
        var found = store.findTopUpForUpdate(reference);

        if (found.isEmpty()) {
            store.audit(callback, UNMATCHED);
            return;
        }

        var payment = found.get();
        var status = payment.getStatus();
        var outcome = callback.outcome();
        var kind = outcome.kind();

        if (kind != BillerOutcome.Kind.CONFIRMED && kind != BillerOutcome.Kind.REFUSED) {
            throw new IllegalArgumentException("Expected a final TopUpNet outcome");
        }

        boolean confirmed = kind == BillerOutcome.Kind.CONFIRMED;

        if (status == COMPLETED || status == REFUNDED) {
            boolean sameResult = confirmed == (status == COMPLETED);
            store.audit(callback, sameResult ? DUPLICATE : CONFLICT);
            return;
        }

        if (status != SENT_TO_BILLER && status != UNKNOWN) {
            store.audit(callback, INELIGIBLE);
            return;
        }

        var wallet = wallets.orElseThrow(() -> unavailable("Wallet unavailable"));
        PaymentStatusChanged notification;

        if (confirmed) {
            if (!wallet.captureHeldFunds(reference)) {
                throw unavailable("Could not capture the hold");
            }
            payment.moveTo(COMPLETED);
            if (payment.getAgentCommission().signum() > 0 && payment.getAgentWalletId() != null) {
                wallet.creditWallet(
                        payment.getAgentWalletId(),
                        payment.getAgentCommission(),
                        "COMM-" + reference);
            }
            notification = new PaymentStatusChanged(reference, COMPLETED, null);
        } else {
            payment.moveTo(FAILED);
            if (!wallet.releaseHeldFunds(reference)) {
                throw unavailable("Could not release the hold");
            }
            payment.moveTo(REFUNDED);

            String reason = outcome.reasonMessage();
            if (reason == null || reason.isBlank()) {
                reason = outcome.reasonCode();
            }
            notification = new PaymentStatusChanged(reference, FAILED, reason);
        }

        store.save(reference, payment, outcome);
        store.audit(callback, APPLIED);
        events.publishEvent(notification);
    }

    private static ResponseStatusException unavailable(String reason) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, reason);
    }
}