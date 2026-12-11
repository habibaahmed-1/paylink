package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;

import java.math.BigDecimal;

public class SinglePaymentLimitCheck implements PaymentCheck {

    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;

    public SinglePaymentLimitCheck(BigDecimal minAmount, BigDecimal maxAmount) {
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
    }

    @Override
    public CheckResult check(Payment payment) {
        BigDecimal amount = payment.getAmount();
        if (amount.compareTo(minAmount) < 0 || amount.compareTo(maxAmount) > 0) {
            return CheckResult.rejected("SINGLE_PAYMENT_LIMIT");
        }
        return CheckResult.ok();
    }
}
