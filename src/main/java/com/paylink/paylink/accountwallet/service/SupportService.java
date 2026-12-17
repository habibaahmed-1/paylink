package com.paylink.paylink.accountwallet.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import com.paylink.paylink.shared.events.AccountUnblockedEvent;

@Service
public class SupportService {

    private final AccountService accountService;
    private final PaymentQueryService paymentQueryService;
    private final PaymentAuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public SupportService(
            AccountService accountService,
            PaymentRepository paymentRepository,
            PaymentAuditService auditService
    ) {
        this(accountService, paymentRepository, auditService, null);
    }

    @Autowired
    public SupportService(
            AccountService accountService,
            PaymentRepository paymentRepository,
            PaymentAuditService auditService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.accountService = accountService;
        this.paymentQueryService =
                new PaymentQueryService(paymentRepository);
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public Payment findPayment(String paymentReference) {

        if (paymentReference == null
                || paymentReference.isBlank()) {
            throw new IllegalArgumentException(
                    "Payment reference is required"
            );
        }

        return paymentQueryService
                .getPaymentStatus(paymentReference)
                .orElseThrow(() ->
                        new IllegalArgumentException("PAYMENT_NOT_FOUND")
                );
    }

    @Transactional(readOnly = true)
    public List<Payment> getPaymentHistory(Long customerId) {

        var customer = accountService.getAccount(customerId);

        if (customer.walletId() == null) {
            throw new IllegalArgumentException("WALLET_NOT_FOUND");
        }

        return paymentQueryService.getPaymentHistory(
                customer.walletId()
        );
    }

    @Transactional
    public void blockAccount(
            Long customerId,
            String reason,
            String actor
    ) {

        accountService.applyBlock(customerId, reason);

        auditService.recordStaffAction(
                "BLOCK_ACCOUNT",
                actor,
                "CUSTOMER",
                customerId.toString(),
                reason
        );
    }

    @Transactional
    public void unblockAccount(
            Long customerId,
            String reason,
            String actor
    ) {

        accountService.liftManualBlock(customerId);

        if (eventPublisher != null) {
            var customer = accountService.getAccount(customerId);
            Long walletId = customer != null ? customer.walletId() : null;
            eventPublisher.publishEvent(new AccountUnblockedEvent(customerId, walletId));
        }

        auditService.recordStaffAction(
                "UNBLOCK_ACCOUNT",
                actor,
                "CUSTOMER",
                customerId.toString(),
                reason
        );
    }
}
