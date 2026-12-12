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
        if (access.getAccountRestrictionStatus(payment.getCustomerId())) {
            return CheckResult.rejected("ACCOUNT_BLOCKED");
        }
        return CheckResult.ok();
    }
}