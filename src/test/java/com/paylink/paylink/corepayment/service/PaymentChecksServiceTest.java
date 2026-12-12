package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentChecksServiceTest {

    private final Payment payment = new Payment("PAY-1001", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("2.50"));

    @Test
    void emptyChainPasses() {
        PaymentChecksService service = new PaymentChecksService(List.of());
        assertTrue(service.checkFraudRules(payment).passed());
    }

    @Test
    void passesWhenEveryCheckPasses() {
        PaymentChecksService service = new PaymentChecksService(List.of(
                p -> CheckResult.ok(),
                p -> CheckResult.ok()));
        assertTrue(service.checkFraudRules(payment).passed());
    }

    @Test
    void returnsTheFirstFailureAndSkipsTheRest() {
        List<String> called = new ArrayList<>();
        PaymentChecksService service = new PaymentChecksService(List.of(
                p -> {
                    called.add("first");
                    return CheckResult.ok();
                },
                p -> {
                    called.add("second");
                    return CheckResult.rejected("A");
                },
                p -> {
                    called.add("third");
                    return CheckResult.rejected("B");
                }));

        CheckResult result = service.checkFraudRules(payment);

        assertFalse(result.passed());
        assertEquals("A", result.reasonCode());
        assertEquals(List.of("first", "second"), called);
    }
}