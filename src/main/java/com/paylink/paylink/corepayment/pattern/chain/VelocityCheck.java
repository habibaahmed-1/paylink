package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentActivityReader;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class VelocityCheck implements PaymentCheck {

    private final SystemLimitsPort limits;
    private final PaymentActivityReader activity;
    private final Clock clock;
    private final Map<Long, Instant> blockedUntilByWallet = new ConcurrentHashMap<>();
    private final Map<Long, Instant> clearedAtByWallet = new ConcurrentHashMap<>();

    public VelocityCheck(SystemLimitsPort limits, PaymentActivityReader activity, Clock clock) {
        this.limits = limits;
        this.activity = activity;
        this.clock = clock;
    }

    public void clearBlock(Long walletId) {
        if (walletId != null) {
            blockedUntilByWallet.remove(walletId);
            clearedAtByWallet.put(walletId, clock.instant());
        }
    }

    @Override
    public CheckResult check(Payment payment) {
        Instant now = clock.instant();
        Long walletId = payment.getWalletId();

        Instant blockedUntil = blockedUntilByWallet.get(walletId);
        if (blockedUntil != null && now.isBefore(blockedUntil)) {
            return CheckResult.rejected("VELOCITY_BLOCKED");
        }

        Instant windowStart = now.minusSeconds(limits.getVelocityWindowSeconds());
        Instant clearedAt = clearedAtByWallet.get(walletId);
        if (clearedAt != null && clearedAt.isAfter(windowStart)) {
            windowStart = clearedAt;
        }

        int recentPayments = activity.countPaymentsSince(walletId, windowStart);
        if (recentPayments >= limits.getVelocityMaxPayments()) {
            blockedUntilByWallet.put(walletId,
                    now.plus(Duration.ofMinutes(limits.getVelocityBlockMinutes())));
            return CheckResult.rejected("VELOCITY_BLOCKED");
        }
        return CheckResult.ok();
    }
}
