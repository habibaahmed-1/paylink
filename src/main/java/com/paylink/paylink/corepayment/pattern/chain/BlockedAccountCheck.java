package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.shared.contracts.AccountAccessPort;

public class BlockedAccountCheck implements PaymentCheck {

    private final AccountAccessPort access;

    public BlockedAccountCheck(AccountAccessPort access) {
        this.access = access;
    }

    @Override
    public CheckResult check(Payment payment) {
        try {
            if (access.getAccountRestrictionStatus(payment.getCustomerId())) {
                return CheckResult.rejected("ACCOUNT_BLOCKED");
            }
        } catch (IllegalArgumentException customerNotFound) {
            return CheckResult.rejected("CUSTOMER_NOT_FOUND");
        }
        return CheckResult.ok();
    }
}