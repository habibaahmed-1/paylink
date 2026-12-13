package com.paylink.paylink.integration.ports;

import com.paylink.paylink.corepayment.domain.Payment;

import java.util.Optional;

public interface TopUpPaymentStore {

    // Find only TopUpNet payments and lock the row until the transaction ends.
    Optional<Payment> findTopUpForUpdate(String paymentReference);

    // Persist the payment state and any refusal details from the provider.
    void save(String paymentReference, Payment payment, BillerOutcome outcome);

    // Record the event ID, payment reference, and decision in the same transaction.
    void audit(VerifiedCallback callback, Decision decision);

    enum Decision {
        APPLIED,
        DUPLICATE,
        CONFLICT,
        UNMATCHED,
        INELIGIBLE
    }
}