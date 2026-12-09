package com.paylink.paylink.shared.contracts;

import java.math.BigDecimal;

public interface SystemLimitsPort {
    BigDecimal getDailyLimitBasic();
    BigDecimal getDailyLimitVerified();
    BigDecimal getMinPaymentAmount();
    BigDecimal getMaxPaymentAmount();
    int getVelocityMaxPayments();
    int getVelocityWindowSeconds();
    int getVelocityBlockMinutes();
}
