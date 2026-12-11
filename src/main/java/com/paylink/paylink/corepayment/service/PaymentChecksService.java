package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.corepayment.pattern.chain.PaymentCheck;

import java.util.List;

public class PaymentChecksService {

    private final List<PaymentCheck> checks;

    public PaymentChecksService(List<PaymentCheck> checks) {
        this.checks = List.copyOf(checks);
    }

    public CheckResult checkFraudRules(Payment payment) {
        for (PaymentCheck check : checks) {
            CheckResult result = check.check(payment);
            if (!result.passed()) {
                return result;
            }
        }
        return CheckResult.ok();
    }
}