package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentVolumeReader;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

public class DailyLimitCheck implements PaymentCheck {

    private final SystemLimitsPort limits;
    private final AccountAccessPort access;
    private final PaymentVolumeReader volume;
    private final Clock clock;
    private final ZoneId zone;

    public DailyLimitCheck(SystemLimitsPort limits, AccountAccessPort access,
                           PaymentVolumeReader volume, Clock clock, ZoneId zone) {
        this.limits = limits;
        this.access = access;
        this.volume = volume;
        this.clock = clock;
        this.zone = zone;
    }

    @Override
    public CheckResult check(Payment payment) {
        Long walletId = payment.getWalletId();
        boolean verified;
        try {
            verified = access.getVerificationLevel(payment.getCustomerId())
                    == VerificationLevel.VERIFIED;
        } catch (IllegalArgumentException customerNotFound) {
            return CheckResult.rejected("CUSTOMER_NOT_FOUND");
        }
        BigDecimal limit = verified
                ? limits.getDailyLimitVerified()
                : limits.getDailyLimitBasic();

        Instant startOfDay = clock.instant().atZone(zone)
                .toLocalDate().atStartOfDay(zone).toInstant();
        BigDecimal usedToday = volume.totalCountedAmountSince(walletId, startOfDay);

        if (usedToday.add(payment.getAmount()).compareTo(limit) > 0) {
            return CheckResult.rejected("DAILY_LIMIT_EXCEEDED");
        }
        return CheckResult.ok();
    }
}