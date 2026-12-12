package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.pattern.chain.CheckResult;
import com.paylink.paylink.corepayment.pattern.chain.PaymentCheck;
import com.paylink.paylink.corepayment.pattern.chain.SinglePaymentLimitCheck;
import com.paylink.paylink.corepayment.support.FakeFeePort;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentServiceTest {

    private final FakeWalletPort wallet = new FakeWalletPort();
    private final FakeFeePort feePort = new FakeFeePort();
    private final UUID serviceId = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final AtomicInteger counter = new AtomicInteger(1000);

    private PaymentService serviceWith(PaymentCheck... checks) {
        return new PaymentService(
                feePort,
                wallet,
                new PaymentChecksService(List.of(checks)),
                () -> "PAY-" + counter.incrementAndGet());
    }

    private InitiatePaymentCommand command(String amount) {
        return new InitiatePaymentCommand(1L, serviceId, new BigDecimal(amount));
    }

    @Test
    void holdsBillPlusFeeWhenAllChecksPass() {
        InitiatePaymentResult result =
                serviceWith(p -> CheckResult.ok()).initiatePayment(command("350.00"));

        assertTrue(result.isAccepted());
        assertEquals(PaymentStatus.FUNDS_HELD, result.payment().getStatus());
        assertEquals(0, new BigDecimal("352.50").compareTo(wallet.heldAmount));
        assertEquals("PAY-1001", wallet.heldReference);
        assertEquals(1L, wallet.heldWalletId);
    }

    @Test
    void usesTheFeeFromFeePort() {
        InitiatePaymentResult result =
                serviceWith(p -> CheckResult.ok()).initiatePayment(command("350.00"));

        assertEquals(serviceId, feePort.askedService);
        assertEquals(0, new BigDecimal("350.00").compareTo(feePort.askedAmount));
        assertEquals(0, new BigDecimal("2.50").compareTo(result.payment().getFee()));
    }

    @Test
    void rejectsAndHoldsNothingWhenACheckFails() {
        InitiatePaymentResult result = serviceWith(p -> CheckResult.rejected("VELOCITY_BLOCKED"))
                .initiatePayment(command("350.00"));

        assertFalse(result.isAccepted());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("VELOCITY_BLOCKED", result.reasonCode());
        assertEquals(0, wallet.holdCalls);
    }

    @Test
    void rejectsWhenTheWalletCannotHoldTheFunds() {
        wallet.holdResult = false;

        InitiatePaymentResult result =
                serviceWith(p -> CheckResult.ok()).initiatePayment(command("350.00"));

        assertFalse(result.isAccepted());
        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("INSUFFICIENT_FUNDS", result.reasonCode());
    }

    @Test
    void realSingleLimitCheckRejectsAnAmountAboveTheMaximum() {
        InitiatePaymentResult result =
                serviceWith(new SinglePaymentLimitCheck(new FakeSystemLimitsPort()))
                        .initiatePayment(command("10000.01"));

        assertEquals(PaymentStatus.REJECTED, result.payment().getStatus());
        assertEquals("SINGLE_PAYMENT_LIMIT", result.reasonCode());
        assertEquals(0, wallet.holdCalls);
    }
}