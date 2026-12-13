package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;

import java.math.BigDecimal;

public class SinglePaymentLimitCheck implements PaymentCheck {
    private final SystemLimitsPort limits;
    
    public SinglePaymentLimitCheck(SystemLimitsPort limits) {
        this.limits = limits;
    }

    @Override
    public CheckResult check(Payment payment) {
        BigDecimal amount = payment.getAmount();
        if (amount.compareTo(limits.getMinPaymentAmount()) < 0
                || amount.compareTo(limits.getMaxPaymentAmount()) > 0) {
            return CheckResult.rejected("SINGLE_PAYMENT_LIMIT");
        }
        return CheckResult.ok();
    }
}