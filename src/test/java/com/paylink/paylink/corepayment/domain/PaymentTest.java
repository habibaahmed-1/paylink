package com.paylink.paylink.corepayment.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentTest {

    private Payment newPayment() {
        return new Payment("PAY-1001", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("2.50"));
    }

    @Test
    void newPaymentStartsAsInitiated() {
        assertEquals(PaymentStatus.INITIATED, newPayment().getStatus());
    }

    @Test
    void totalToHoldIsAmountPlusFee() {
        BigDecimal total = newPayment().totalToHold();
        assertEquals(0, new BigDecimal("352.50").compareTo(total));
    }

    @Test
    void moveToAllowedStatusChangesStatus() {
        Payment payment = newPayment();
        payment.moveTo(PaymentStatus.FUNDS_HELD);
        assertEquals(PaymentStatus.FUNDS_HELD, payment.getStatus());
    }

    @Test
    void moveToNotAllowedStatusThrowsAndKeepsStatus() {
        Payment payment = newPayment();
        assertThrows(IllegalStateException.class,
                () -> payment.moveTo(PaymentStatus.COMPLETED));
        assertEquals(PaymentStatus.INITIATED, payment.getStatus());
    }

    @Test
    void amountMustBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> new Payment("PAY-1001", 1L, 1L, BigDecimal.ZERO, new BigDecimal("2.50")));
    }

    @Test
    void feeCannotBeNegative() {
        assertThrows(IllegalArgumentException.class,
                () -> new Payment("PAY-1001", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("-1")));
    }

    @Test
    void keepsTheWalletThatPays() {
        assertEquals(1L, newPayment().getWalletId());
    }

    @Test
    void walletIsRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new Payment("PAY-1001", null, 1L, new BigDecimal("350.00"), new BigDecimal("2.50")));
    }

    @Test
    void keepsThePaymentReference() {
        assertEquals("PAY-1001", newPayment().getPaymentReference());
    }

    @Test
    void paymentReferenceIsRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new Payment(" ", 1L, 1L, new BigDecimal("350.00"), new BigDecimal("2.50")));
    }

    @Test
    void keepsTheCustomer() {
        assertEquals(1L, newPayment().getCustomerId());
    }

    @Test
    void customerIsRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new Payment("PAY-1001", 1L, null,
                        new BigDecimal("350.00"), new BigDecimal("2.50")));
    }

    @Test
    void moveToRecordsWhenTheStatusChanged() {
        Payment payment = newPayment();
        java.time.Instant at = java.time.Instant.parse("2026-12-13T10:00:00Z");

        payment.moveTo(PaymentStatus.FUNDS_HELD, at);

        assertEquals(at, payment.getStatusChangedAt());
    }
}