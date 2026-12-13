package com.paylink.paylink.corepayment.domain;

import com.paylink.paylink.corepayment.pattern.state.PaymentStates;

public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    COMPLETED,
    FAILED,
    UNKNOWN,
    REJECTED,
    REFUNDED;

    public boolean canMoveTo(PaymentStatus next) {
        return PaymentStates.of(this).canMoveTo(next);
    }

    public boolean countsTowardDailyLimit() {
        return PaymentStates.of(this).countsTowardDailyLimit();
    }

    public boolean isFinal() {
        return PaymentStates.of(this).isFinal();
    }

    public boolean acceptsBillerOutcome() {
        return PaymentStates.of(this).acceptsBillerOutcome();
    }
}