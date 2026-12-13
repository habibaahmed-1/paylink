package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.support.FakeAccountAccessPort;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import com.paylink.paylink.corepayment.support.MutableClock;
import com.paylink.paylink.shared.contracts.VerificationLevel;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailyLimitCheckTest {

    private final AtomicReference<BigDecimal> used = new AtomicReference<>(BigDecimal.ZERO);
    private final AtomicReference<Instant> askedSince = new AtomicReference<>();
    private final FakeAccountAccessPort access = new FakeAccountAccessPort();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T22:30:00Z"));
    private final DailyLimitCheck check = new DailyLimitCheck(
            new FakeSystemLimitsPort(),
            access,
            (walletId, since) -> {
                askedSince.set(since);
                return used.get();
            },
            clock,
            ZoneId.of("Africa/Cairo"));

    private Payment paymentOf(String amount) {
        return new Payment("PAY-1001", 1L, 1L, new BigDecimal(amount), new BigDecimal("2.50"));
    }

    @Test
    void basicWalletCanReachTheLimitExactly() {
        used.set(new BigDecimal("4800.00"));
        assertTrue(check.check(paymentOf("200.00")).passed());
    }

    @Test
    void basicWalletIsRejectedAboveTheLimit() {
        used.set(new BigDecimal("4800.00"));
        CheckResult result = check.check(paymentOf("200.01"));
        assertFalse(result.passed());
        assertEquals("DAILY_LIMIT_EXCEEDED", result.reasonCode());
    }

    @Test
    void verifiedWalletHasAHigherLimit() {
        access.level = VerificationLevel.VERIFIED;
        used.set(new BigDecimal("20000.00"));
        assertTrue(check.check(paymentOf("10000.00")).passed());
    }

    @Test
    void verifiedWalletIsRejectedAboveItsLimit() {
        access.level = VerificationLevel.VERIFIED;
        used.set(new BigDecimal("25000.00"));
        assertFalse(check.check(paymentOf("5000.01")).passed());
    }

    @Test
    void countsFromTheStartOfTheCairoDay() {
        check.check(paymentOf("100.00"));
        assertEquals(Instant.parse("2026-12-11T22:00:00Z"), askedSince.get());
    }

    @Test
    void rejectsWhenTheCustomerDoesNotExist() {
        access.customerNotFound = true;

        CheckResult result = check.check(paymentOf("100.00"));

        assertFalse(result.passed());
        assertEquals("CUSTOMER_NOT_FOUND", result.reasonCode());
    }
}