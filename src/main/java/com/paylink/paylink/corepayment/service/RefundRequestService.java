package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundRequestRepository;
import com.paylink.paylink.corepayment.domain.RefundStatus;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.function.Supplier;

@Transactional
public class RefundRequestService {

    private final PaymentRepository payments;
    private final RefundRequestRepository refunds;
    private final WalletPort wallet;
    private final Clock clock;
    private final Supplier<String> referenceSupplier;

    public RefundRequestService(PaymentRepository payments,
                                RefundRequestRepository refunds,
                                WalletPort wallet,
                                Clock clock,
                                Supplier<String> referenceSupplier) {
        this.payments = payments;
        this.refunds = refunds;
        this.wallet = wallet;
        this.clock = clock;
        this.referenceSupplier = referenceSupplier;
    }

    public RefundResult requestCompletedRefund(String paymentReference, Long customerId, String reason) {
        Optional<Payment> found = payments.findByPaymentReference(paymentReference)
                .filter(payment -> customerId.equals(payment.getCustomerId()));
        if (found.isEmpty()) {
            return RefundResult.failed("PAYMENT_NOT_FOUND");
        }
        Payment payment = found.get();
        if (payment.getStatus() != PaymentStatus.COMPLETED) {
            return RefundResult.failed("INVALID_TRANSITION");
        }
        if (refunds.findActiveByPaymentReference(paymentReference).isPresent()) {
            return RefundResult.failed("DUPLICATE_CONFLICT");
        }
        RefundRequest request = new RefundRequest(referenceSupplier.get(), paymentReference,
                customerId, payment.totalToHold(), reason, clock.instant());
        return RefundResult.ok(refunds.save(request));
    }

    public RefundResult approveRefund(String refundReference, String supportAgent) {
        Optional<RefundRequest> found = refunds.findByRefundReference(refundReference);
        if (found.isEmpty()) {
            return RefundResult.failed("REFUND_NOT_FOUND");
        }
        RefundRequest request = found.get();
        if (request.getStatus() != RefundStatus.PENDING) {
            return RefundResult.failed("INVALID_TRANSITION");
        }
        Payment payment = payments.findByPaymentReference(request.getPaymentReference()).orElseThrow();
        boolean credited = wallet.creditWallet(
                payment.getWalletId(), request.getAmount(), "REFUND-" + refundReference);
        if (!credited) {
            return RefundResult.failed("REFUND_FAILED");
        }
        request.approve(supportAgent, clock.instant());
        return RefundResult.ok(refunds.save(request));
    }

    public RefundResult rejectRefund(String refundReference, String supportAgent, String note) {
        Optional<RefundRequest> found = refunds.findByRefundReference(refundReference);
        if (found.isEmpty()) {
            return RefundResult.failed("REFUND_NOT_FOUND");
        }
        RefundRequest request = found.get();
        if (request.getStatus() != RefundStatus.PENDING) {
            return RefundResult.failed("INVALID_TRANSITION");
        }
        request.reject(supportAgent, note, clock.instant());
        return RefundResult.ok(refunds.save(request));
    }
}