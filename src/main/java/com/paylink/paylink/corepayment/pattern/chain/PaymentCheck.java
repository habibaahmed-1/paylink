package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;

public interface PaymentCheck {

    CheckResult check(Payment payment);
}
