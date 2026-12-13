package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import com.paylink.paylink.corepayment.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VelocityCheckTest {

    private final AtomicInteger recentCount = new AtomicInteger(0);
    private final AtomicReference<Instant> askedSince = new AtomicReference<>();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
    private final VelocityCheck check = new VelocityCheck(
            new FakeSystemLimitsPort(),
            (walletId, since) -> {
                askedSince.set(since);
                return recentCount.get();
            },
            clock);
    private final Payment payment =
            new Payment("PAY-1001", 1L, new BigDecimal("50.00"), new BigDecimal("2.50"));

    @Test
    void allowsPaymentWhenFewerThanFivePaymentsInTheWindow() {
        recentCount.set(4);
        assertTrue(check.check(payment).passed());
    }

    @Test
    void rejectsTheSixthPaymentInTheWindow() {
        recentCount.set(5);
        CheckResult result = check.check(payment);
        assertFalse(result.passed());
        assertEquals("VELOCITY_BLOCKED", result.reasonCode());
    }

    @Test
    void looksBackSixtySeconds() {
        check.check(payment);
        assertEquals(clock.instant().minusSeconds(60), askedSince.get());
    }

    @Test
    void walletStaysBlockedForNineMinutes() {
        recentCount.set(5);
        check.check(payment);

        recentCount.set(0);
        clock.advance(Duration.ofMinutes(9));
        assertFalse(check.check(payment).passed());
    }

    @Test
    void walletIsUnblockedAfterTenMinutes() {
        recentCount.set(5);
        check.check(payment);

        recentCount.set(0);
        clock.advance(Duration.ofMinutes(10));
        assertTrue(check.check(payment).passed());
    }
}