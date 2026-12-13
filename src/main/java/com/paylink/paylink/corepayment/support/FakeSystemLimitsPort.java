package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.shared.contracts.SystemLimitsPort;

import java.math.BigDecimal;

public class FakeSystemLimitsPort implements SystemLimitsPort {

    @Override
    public BigDecimal getDailyLimitBasic() {
        return new BigDecimal("5000.00");
    }

    @Override
    public BigDecimal getDailyLimitVerified() {
        return new BigDecimal("30000.00");
    }

    @Override
    public BigDecimal getMinPaymentAmount() {
        return new BigDecimal("5.00");
    }

    @Override
    public BigDecimal getMaxPaymentAmount() {
        return new BigDecimal("10000.00");
    }

    @Override
    public int getVelocityMaxPayments() {
        return 5;
    }

    @Override
    public int getVelocityWindowSeconds() {
        return 60;
    }

    @Override
    public int getVelocityBlockMinutes() {
        return 10;
    }
}