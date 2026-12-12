package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.service.PaymentRecheckPolicy;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PaymentRecheckPolicyTest {

    private final PaymentRecheckPolicy policy = new PaymentRecheckPolicy();

    @Test
    void callbackDeadlineStartsAtAcceptanceAndIncludesTheFiveMinuteBoundary() {
        Instant acceptedAt = Instant.parse("2026-12-12T10:00:00Z");
        Instant deadline = Instant.parse("2026-12-12T10:05:00Z");

        assertFalse(policy.callbackDeadlineReached(
                PaymentStatus.SENT_TO_BILLER, acceptedAt, deadline.minusMillis(1)
        ));
        assertTrue(policy.callbackDeadlineReached(
                PaymentStatus.SENT_TO_BILLER, acceptedAt, deadline
        ));
        assertTrue(policy.callbackDeadlineReached(
                PaymentStatus.SENT_TO_BILLER, acceptedAt, deadline.plusSeconds(30)
        ));
    }

    @Test
    void completedPaymentDoesNotExpireWhenCallbackDeadlinePasses() {
        Instant acceptedAt = Instant.parse("2026-12-12T10:00:00Z");

        assertFalse(policy.callbackDeadlineReached(
                PaymentStatus.COMPLETED, acceptedAt, acceptedAt.plusSeconds(600)
        ));
    }

    @Test
    void schedulesAllThreeChecksFromTheSameUnknownEntryTime() {
        Instant unknownSince = Instant.parse("2026-12-12T10:05:00Z");

        assertEquals(Optional.of(Instant.parse("2026-12-12T10:06:00Z")),
                policy.nextRecheckAt(PaymentStatus.UNKNOWN, unknownSince, 0));
        assertEquals(Optional.of(Instant.parse("2026-12-12T10:10:00Z")),
                policy.nextRecheckAt(PaymentStatus.UNKNOWN, unknownSince, 1));
        assertEquals(Optional.of(Instant.parse("2026-12-12T10:20:00Z")),
                policy.nextRecheckAt(PaymentStatus.UNKNOWN, unknownSince, 2));
    }

    @Test
    void stopsSchedulingOncePaymentIsResolved() {
        Instant unknownSince = Instant.parse("2026-12-12T10:05:00Z");

        for (PaymentStatus status : new PaymentStatus[]{
                PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.REFUNDED
        }) {
            assertTrue(policy.nextRecheckAt(status, unknownSince, 1).isEmpty());
        }
    }

    @Test
    void doesNotScheduleAFourthCheckForAnUnresolvedPayment() {
        Instant unknownSince = Instant.parse("2026-12-12T10:05:00Z");

        assertTrue(policy.nextRecheckAt(PaymentStatus.UNKNOWN, unknownSince, 3).isEmpty());
    }
}