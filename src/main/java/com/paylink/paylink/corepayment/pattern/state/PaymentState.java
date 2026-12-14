package com.paylink.paylink.corepayment.pattern.state;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.util.Set;

public interface PaymentState {

    PaymentStatus status();

    Set<PaymentStatus> allowedNext();

    default boolean canMoveTo(PaymentStatus next) {
        return allowedNext().contains(next);
    }

    default boolean isFinal() {
        return allowedNext().isEmpty();
    }

    default boolean countsTowardDailyLimit() {
        return false;
    }

    default boolean acceptsBillerOutcome() {
        return false;
    }
}