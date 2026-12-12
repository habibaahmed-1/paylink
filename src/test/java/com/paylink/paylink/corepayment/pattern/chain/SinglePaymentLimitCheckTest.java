package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SinglePaymentLimitCheckTest {

    private final SinglePaymentLimitCheck check = 
        new SinglePaymentLimitCheck(new FakeSystemLimitsPort());

    private Payment paymentOf(String amount) {
        return new Payment("PAY-1001", 1L, new BigDecimal(amount), new BigDecimal("2.50"));
    }

    @Test
    void amountInsideRangePasses() {
        assertTrue(check.check(paymentOf("350.00")).passed());
    }

    @Test
    void minimumAmountPasses() {
        assertTrue(check.check(paymentOf("5.00")).passed());
    }

    @Test
    void maximumAmountPasses() {
        assertTrue(check.check(paymentOf("10000.00")).passed());
    }

    @Test
    void amountBelowMinimumIsRejected() {
        CheckResult result = check.check(paymentOf("4.99"));
        assertFalse(result.passed());
        assertEquals("SINGLE_PAYMENT_LIMIT", result.reasonCode());
    }

    @Test
    void amountAboveMaximumIsRejected() {
        CheckResult result = check.check(paymentOf("10000.01"));
        assertFalse(result.passed());
        assertEquals("SINGLE_PAYMENT_LIMIT", result.reasonCode());
    }
}
