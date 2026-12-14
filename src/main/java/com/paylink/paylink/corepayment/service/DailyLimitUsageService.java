package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.PaymentVolumeReader;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

public class DailyLimitUsageService {

    private final SystemLimitsPort limits;
    private final AccountAccessPort access;
    private final PaymentVolumeReader volume;
    private final Clock clock;
    private final ZoneId zone;

    public DailyLimitUsageService(SystemLimitsPort limits, AccountAccessPort access,
                                  PaymentVolumeReader volume, Clock clock, ZoneId zone) {
        this.limits = limits;
        this.access = access;
        this.volume = volume;
        this.clock = clock;
        this.zone = zone;
    }

    public DailyLimitUsage getDailyLimitUsage(Long customerId, Long walletId) {
        BigDecimal limit = access.getVerificationLevel(customerId) == VerificationLevel.VERIFIED
                ? limits.getDailyLimitVerified()
                : limits.getDailyLimitBasic();
        Instant startOfDay = clock.instant().atZone(zone).toLocalDate().atStartOfDay(zone).toInstant();
        BigDecimal used = volume.totalCountedAmountSince(walletId, startOfDay);
        BigDecimal remaining = limit.subtract(used).max(BigDecimal.ZERO);
        return new DailyLimitUsage(used, limit, remaining);
    }
}