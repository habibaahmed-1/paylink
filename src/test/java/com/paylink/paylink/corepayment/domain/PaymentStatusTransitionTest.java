package com.paylink.paylink.corepayment.domain;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED = Map.of(
        PaymentStatus.INITIATED, Set.of(PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED),
        PaymentStatus.FUNDS_HELD, Set.of(PaymentStatus.SENT_TO_BILLER),
        PaymentStatus.SENT_TO_BILLER, Set.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.UNKNOWN),
        PaymentStatus.UNKNOWN, Set.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED),
        PaymentStatus.FAILED, Set.of(PaymentStatus.REFUNDED),
        PaymentStatus.COMPLETED, Set.of(),
        PaymentStatus.REJECTED, Set.of(),
        PaymentStatus.REFUNDED, Set.of()
    );

    @Test
    void everyPairMatchesTheLifecycleTable() {
        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {
                boolean expected = ALLOWED.get(from).contains(to);
                assertEquals(expected, from.canMoveTo(to), from + " -> " + to);
            }
        }
    }
}