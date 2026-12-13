package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundStatus;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.corepayment.support.InMemoryRefundRequestRepository;
import com.paylink.paylink.corepayment.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefundRequestServiceTest {

    private final Instant now = Instant.parse("2026-12-13T10:00:00Z");
    private final InMemoryPaymentRepository payments = new InMemoryPaymentRepository();
    private final InMemoryRefundRequestRepository refunds = new InMemoryRefundRequestRepository();
    private final AtomicInteger creditCalls = new AtomicInteger();
    private boolean creditResult = true;
    private Long creditedWallet;
    private BigDecimal creditedAmount;
    private String creditedReference;
    private final AtomicInteger counter = new AtomicInteger();

    private final FakeWalletPort wallet = new FakeWalletPort() {
        @Override
        public boolean creditWallet(Long walletId, BigDecimal amount, String reference) {
            creditCalls.incrementAndGet();
            creditedWallet = walletId;
            creditedAmount = amount;
            creditedReference = reference;
            return creditResult;
        }
    };

    private final RefundRequestService service = new RefundRequestService(
            payments, refunds, wallet, new MutableClock(now),
            () -> "RF-" + counter.incrementAndGet());

    private Payment savePayment(String reference, long customerId, PaymentStatus... path) {
        Payment payment = new Payment(reference, 5L, customerId,
                new BigDecimal("350.00"), new BigDecimal("2.50"));
        for (PaymentStatus next : path) {
            payment.moveTo(next);
        }
        payments.save(payment);
        return payment;
    }

    private Payment saveCompleted(String reference, long customerId) {
        return savePayment(reference, customerId,
                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);
    }

    @Test
    void aCompletedPaymentCanBeRefundRequestedByItsOwner() {
        saveCompleted("PAY-1", 7L);

        RefundResult result = service.requestCompletedRefund("PAY-1", 7L, "Wrong meter");

        assertTrue(result.isSuccess());
        assertEquals("RF-1", result.request().getRefundReference());
        assertEquals(RefundStatus.PENDING, result.request().getStatus());
        assertEquals(0, new BigDecimal("352.50").compareTo(result.request().getAmount()));
        assertEquals(0, creditCalls.get());
    }

    @Test
    void anUnknownPaymentIsNotFound() {
        RefundResult result = service.requestCompletedRefund("PAY-9", 7L, "x");

        assertFalse(result.isSuccess());
        assertEquals("PAYMENT_NOT_FOUND", result.reasonCode());
    }

    @Test
    void anotherCustomersPaymentLooksLikeItDoesNotExist() {
        saveCompleted("PAY-1", 7L);

        RefundResult result = service.requestCompletedRefund("PAY-1", 8L, "x");

        assertEquals("PAYMENT_NOT_FOUND", result.reasonCode());
    }

    @Test
    void onlyCompletedPaymentsCanBeRefundRequested() {
        savePayment("PAY-2", 7L, PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
                PaymentStatus.UNKNOWN);

        RefundResult result = service.requestCompletedRefund("PAY-2", 7L, "x");

        assertEquals("INVALID_TRANSITION", result.reasonCode());
    }

    @Test
    void aSecondOpenRequestOnTheSamePaymentIsRefused() {
        saveCompleted("PAY-1", 7L);
        service.requestCompletedRefund("PAY-1", 7L, "first");

        RefundResult second = service.requestCompletedRefund("PAY-1", 7L, "again");

        assertEquals("DUPLICATE_CONFLICT", second.reasonCode());
    }

    @Test
    void approvalCreditsTheWalletOnceAndKeepsThePaymentCompleted() {
        Payment payment = saveCompleted("PAY-1", 7L);
        service.requestCompletedRefund("PAY-1", 7L, "Wrong meter");

        RefundResult result = service.approveRefund("RF-1", "support-1");

        assertTrue(result.isSuccess());
        assertEquals(RefundStatus.APPROVED, result.request().getStatus());
        assertEquals("support-1", result.request().getDecidedBy());
        assertEquals(1, creditCalls.get());
        assertEquals(5L, creditedWallet);
        assertEquals(0, new BigDecimal("352.50").compareTo(creditedAmount));
        assertEquals("REFUND-RF-1", creditedReference);
        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
    }

    @Test
    void approvingTwiceDoesNotCreditTwice() {
        saveCompleted("PAY-1", 7L);
        service.requestCompletedRefund("PAY-1", 7L, "x");
        service.approveRefund("RF-1", "support-1");

        RefundResult again = service.approveRefund("RF-1", "support-1");

        assertEquals("INVALID_TRANSITION", again.reasonCode());
        assertEquals(1, creditCalls.get());
    }

    @Test
    void aFailedCreditLeavesTheRequestPending() {
        saveCompleted("PAY-1", 7L);
        service.requestCompletedRefund("PAY-1", 7L, "x");
        creditResult = false;

        RefundResult result = service.approveRefund("RF-1", "support-1");

        assertEquals("REFUND_FAILED", result.reasonCode());
        assertEquals(RefundStatus.PENDING,
                refunds.findByRefundReference("RF-1").orElseThrow().getStatus());
    }

    @Test
    void rejectionMovesNoMoneyAndAllowsANewRequest() {
        saveCompleted("PAY-1", 7L);
        service.requestCompletedRefund("PAY-1", 7L, "x");

        RefundResult rejected = service.rejectRefund("RF-1", "support-1", "Not eligible");

        assertTrue(rejected.isSuccess());
        assertEquals(RefundStatus.REJECTED, rejected.request().getStatus());
        assertEquals("Not eligible", rejected.request().getDecisionNote());
        assertEquals(0, creditCalls.get());
        assertTrue(service.requestCompletedRefund("PAY-1", 7L, "retry").isSuccess());
    }

    @Test
    void anUnknownRefundReferenceIsNotFound() {
        RefundResult result = service.approveRefund("RF-404", "support-1");

        assertEquals("REFUND_NOT_FOUND", result.reasonCode());
        assertNull(result.request());
    }
}