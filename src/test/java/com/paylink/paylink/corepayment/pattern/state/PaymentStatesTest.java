package com.paylink.paylink.corepayment.pattern.state;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentStatesTest {

    @Test
    void everyStatusHasAState() {
        for (PaymentStatus status : PaymentStatus.values()) {
            assertNotNull(PaymentStates.of(status));
        }
    }

    @Test
    void finalStatesHaveNoWayOut() {
        assertTrue(PaymentStatus.COMPLETED.isFinal());
        assertTrue(PaymentStatus.REJECTED.isFinal());
        assertTrue(PaymentStatus.REFUNDED.isFinal());
        assertFalse(PaymentStatus.UNKNOWN.isFinal());
    }

    @Test
    void onlyStatesWaitingForTheBillerAcceptACallback() {
        assertTrue(PaymentStatus.SENT_TO_BILLER.acceptsBillerOutcome());
        assertTrue(PaymentStatus.UNKNOWN.acceptsBillerOutcome());
        assertFalse(PaymentStatus.COMPLETED.acceptsBillerOutcome());
        assertFalse(PaymentStatus.FAILED.acceptsBillerOutcome());
    }

    @Test
    void anUnknownPaymentIsNeverMovedToRefundedDirectly() {
        assertFalse(PaymentStatus.UNKNOWN.canMoveTo(PaymentStatus.REFUNDED));
    }
}