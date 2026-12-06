package com.paylink.paylink.payment.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentStatusTransitionTest {

    @Test
    void initiatedCanMoveToFundsHeld() {
        assertTrue(PaymentStatus.INITIATED.canMoveTo(PaymentStatus.FUNDS_HELD));
    }

    @Test
    void initiatedCanMoveToRejected() {
        assertTrue(PaymentStatus.INITIATED.canMoveTo(PaymentStatus.REJECTED));
    }

    @Test
    void unknownCannotMoveToRefunded() {
        assertFalse(PaymentStatus.UNKNOWN.canMoveTo(PaymentStatus.REFUNDED));
    }

    @Test
    void completedIsFinal() {
        for (PaymentStatus next : PaymentStatus.values()) {
            assertFalse(PaymentStatus.COMPLETED.canMoveTo(next));
        }
    }
}