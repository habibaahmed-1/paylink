package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.corepayment.pattern.chain.PaymentCheck;
import com.paylink.paylink.corepayment.pattern.chain.VelocityCheck;
import com.paylink.paylink.shared.events.AccountUnblockedEvent;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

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

    public void clearVelocityBlock(Long walletId) {
        if (walletId == null) {
            return;
        }
        for (PaymentCheck check : checks) {
            if (check instanceof VelocityCheck velocityCheck) {
                velocityCheck.clearBlock(walletId);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAccountUnblocked(AccountUnblockedEvent event) {
        if (event != null) {
            clearVelocityBlock(event.walletId());
        }
    }
}
