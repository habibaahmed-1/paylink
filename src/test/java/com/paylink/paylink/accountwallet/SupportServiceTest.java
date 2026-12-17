package com.paylink.paylink.accountwallet;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.accountwallet.service.SupportService;
import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.shared.audit.PaymentAuditService;

class SupportServiceTest {

    private AccountService accountService;
    private PaymentRepository paymentRepository;
    private PaymentAuditService auditService;
    private SupportService supportService;

    @BeforeEach
    void setUp() {

        accountService = mock(AccountService.class);
        paymentRepository = mock(PaymentRepository.class);
        auditService = mock(PaymentAuditService.class);

        supportService = new SupportService(
                accountService,
                paymentRepository,
                auditService
        );
    }

    @Test
    void shouldFindExistingPayment() {

        Payment payment = mock(Payment.class);

        when(paymentRepository.findByPaymentReference("PAY-1"))
                .thenReturn(Optional.of(payment));

        assertSame(
                payment,
                supportService.findPayment("PAY-1")
        );
    }

    @Test
    void shouldRejectUnknownPayment() {

        when(paymentRepository.findByPaymentReference("UNKNOWN"))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> supportService.findPayment("UNKNOWN")
        );

        assertEquals(
                "PAYMENT_NOT_FOUND",
                exception.getMessage()
        );
    }

    @Test
    void shouldRejectEmptyReference() {

        assertThrows(
                IllegalArgumentException.class,
                () -> supportService.findPayment("")
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void shouldBlockAccountAndRecordAudit() {

        supportService.blockAccount(
                1L,
                "Suspicious activity",
                "staff-1"
        );

        verify(accountService).applyBlock(
                1L,
                "Suspicious activity"
        );

        verify(auditService).recordStaffAction(
                "BLOCK_ACCOUNT",
                "staff-1",
                "CUSTOMER",
                "1",
                "Suspicious activity"
        );
    }

    @Test
    void shouldUnblockAccountAndRecordAudit() {

        supportService.unblockAccount(
                1L,
                "Review completed",
                "staff-1"
        );

        verify(accountService).liftManualBlock(1L);

        verify(auditService).recordStaffAction(
                "UNBLOCK_ACCOUNT",
                "staff-1",
                "CUSTOMER",
                "1",
                "Review completed"
        );
    }

    @Test
    void shouldNotRecordSuccessfulAuditWhenBlockingFails() {

        doThrow(new IllegalArgumentException("Customer not found"))
                .when(accountService)
                .applyBlock(999L, "Manual review");

        assertThrows(
                IllegalArgumentException.class,
                () -> supportService.blockAccount(
                        999L,
                        "Manual review",
                        "staff-1"
                )
        );

        verifyNoInteractions(auditService);
    }
}