package com.paylink.paylink.corepayment.service;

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
import static org.junit.jupiter.api.Assertions.assertThrows;

class DailyLimitUsageServiceTest {

    private final FakeAccountAccessPort access = new FakeAccountAccessPort();
    private final AtomicReference<Instant> askedSince = new AtomicReference<>();
    private BigDecimal used = new BigDecimal("1200.00");

    private final DailyLimitUsageService service = new DailyLimitUsageService(
            new FakeSystemLimitsPort(),
            access,
            (walletId, since) -> {
                askedSince.set(since);
                return used;
            },
            new MutableClock(Instant.parse("2026-12-13T10:00:00Z")),
            ZoneId.of("Africa/Cairo"));

    @Test
    void showsWhatIsLeftOfTheBasicLimit() {
        access.level = VerificationLevel.BASIC;

        DailyLimitUsage usage = service.getDailyLimitUsage(7L, 1L);

        assertEquals(0, new BigDecimal("5000").compareTo(usage.limit()));
        assertEquals(0, new BigDecimal("1200.00").compareTo(usage.used()));
        assertEquals(0, new BigDecimal("3800.00").compareTo(usage.remaining()));
    }

    @Test
    void aVerifiedCustomerHasTheHigherLimit() {
        access.level = VerificationLevel.VERIFIED;

        DailyLimitUsage usage = service.getDailyLimitUsage(7L, 1L);

        assertEquals(0, new BigDecimal("30000").compareTo(usage.limit()));
    }

    @Test
    void theRemainingAmountNeverGoesBelowZero() {
        access.level = VerificationLevel.BASIC;
        used = new BigDecimal("6000.00");

        assertEquals(0, BigDecimal.ZERO.compareTo(service.getDailyLimitUsage(7L, 1L).remaining()));
    }

    @Test
    void countsFromTheStartOfTheCairoDay() {
        service.getDailyLimitUsage(7L, 1L);

        assertEquals(Instant.parse("2026-12-12T22:00:00Z"), askedSince.get());
    }

    @Test
    void anUnknownCustomerIsRejected() {
        access.customerNotFound = true;

        assertThrows(IllegalArgumentException.class, () -> service.getDailyLimitUsage(7L, 1L));
    }
}