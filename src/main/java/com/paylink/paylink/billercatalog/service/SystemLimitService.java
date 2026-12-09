package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.domain.SystemLimitConfig;
import com.paylink.paylink.billercatalog.repository.SystemLimitConfigRepository;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class SystemLimitService implements SystemLimitsPort {

    private final SystemLimitConfigRepository repository;

    public SystemLimitService(SystemLimitConfigRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public SystemLimitConfig getCurrentLimits() {
        return repository.findById(SystemLimitConfig.DEFAULT_ID)
                .orElseGet(SystemLimitConfig::defaults);
    }

    @Transactional
    public SystemLimitConfig updateLimits(SystemLimitConfig updated) {
        if (updated == null) {
            throw new IllegalArgumentException("Limits payload is required");
        }
        if (updated.getDailyLimitBasic() == null || updated.getDailyLimitBasic().signum() <= 0
                || updated.getDailyLimitVerified() == null || updated.getDailyLimitVerified().signum() <= 0) {
            throw new IllegalArgumentException("Daily limits must be positive");
        }
        if (updated.getMinPaymentAmount() == null || updated.getMinPaymentAmount().signum() <= 0
                || updated.getMaxPaymentAmount() == null
                || updated.getMaxPaymentAmount().compareTo(updated.getMinPaymentAmount()) < 0) {
            throw new IllegalArgumentException("Invalid per-payment min/max limits");
        }
        if (updated.getVelocityMaxPayments() <= 0 || updated.getVelocityWindowSeconds() <= 0 || updated.getVelocityBlockMinutes() <= 0) {
            throw new IllegalArgumentException("Velocity parameters must be positive");
        }
        SystemLimitConfig toSave = new SystemLimitConfig(
                updated.getDailyLimitBasic(),
                updated.getDailyLimitVerified(),
                updated.getMinPaymentAmount(),
                updated.getMaxPaymentAmount(),
                updated.getVelocityMaxPayments(),
                updated.getVelocityWindowSeconds(),
                updated.getVelocityBlockMinutes()
        );
        return repository.save(toSave);
    }

    @Override
    public BigDecimal getDailyLimitBasic() { return getCurrentLimits().getDailyLimitBasic(); }

    @Override
    public BigDecimal getDailyLimitVerified() { return getCurrentLimits().getDailyLimitVerified(); }

    @Override
    public BigDecimal getMinPaymentAmount() { return getCurrentLimits().getMinPaymentAmount(); }

    @Override
    public BigDecimal getMaxPaymentAmount() { return getCurrentLimits().getMaxPaymentAmount(); }

    @Override
    public int getVelocityMaxPayments() { return getCurrentLimits().getVelocityMaxPayments(); }

    @Override
    public int getVelocityWindowSeconds() { return getCurrentLimits().getVelocityWindowSeconds(); }

    @Override
    public int getVelocityBlockMinutes() { return getCurrentLimits().getVelocityBlockMinutes(); }
}
