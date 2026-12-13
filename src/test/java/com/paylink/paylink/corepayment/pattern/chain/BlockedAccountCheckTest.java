package com.paylink.paylink.corepayment.pattern.chain;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.support.FakeAccountAccessPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockedAccountCheckTest {

    private final FakeAccountAccessPort access = new FakeAccountAccessPort();
    private final BlockedAccountCheck check = new BlockedAccountCheck(access);
    private final Payment payment =
            new Payment("PAY-1001", 1L, 1L, new BigDecimal("50.00"), new BigDecimal("2.50"));
    
    @Test
    void passesWhenTheAccountIsNotBlocked() {
        assertTrue(check.check(payment).passed());
    }

    @Test
    void rejectsWhenTheAccountIsBlocked() {
        access.restricted = true;

        CheckResult result = check.check(payment);

        assertFalse(result.passed());
        assertEquals("ACCOUNT_BLOCKED", result.reasonCode());
    }

    @Test
    void rejectsWhenTheCustomerDoesNotExist() {
        access.customerNotFound = true;

        CheckResult result = check.check(payment);

        assertFalse(result.passed());
        assertEquals("CUSTOMER_NOT_FOUND", result.reasonCode());
    }
}