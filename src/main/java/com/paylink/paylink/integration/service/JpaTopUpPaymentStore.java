package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.repository.SpringDataPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpPaymentStore;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class JpaTopUpPaymentStore implements TopUpPaymentStore {

    private static final String BILLER_CODE = "TOPUP_NET";

    private final SpringDataPaymentRepository payments;
    private final JdbcTemplate jdbc;

    public JpaTopUpPaymentStore(SpringDataPaymentRepository payments, JdbcTemplate jdbc) {
        this.payments = payments;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Payment> findTopUpForUpdate(String paymentReference) {
        return payments.findForUpdateByReferenceAndBillerCode(paymentReference, BILLER_CODE);
    }

    @Override
    public void save(String paymentReference, Payment payment, BillerOutcome outcome) {
        if (!BILLER_CODE.equals(payment.getBillerCode())
                || !payment.getPaymentReference().equals(paymentReference)) {
            throw new IllegalArgumentException("Callback does not match the TopUpNet payment");
        }

        if (outcome.kind() == BillerOutcome.Kind.REFUSED) {
            payment.recordReason(outcome.reasonCode());
        }

        payments.save(payment);
    }

    @Override
    public void audit(VerifiedCallback callback, Decision decision) {
        jdbc.update("""
                INSERT INTO topup_callback_audit
                    (biller_code, payment_reference, external_event_id, payload_hash,
                     outcome_kind, decision)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                callback.billerCode(),
                callback.paymentReference(),
                callback.externalEventId(),
                callback.payloadHash(),
                callback.outcome().kind().name(),
                decision.name());
    }
}