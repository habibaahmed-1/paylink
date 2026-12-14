package com.paylink.paylink.accountwallet.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.accountwallet.service.SupportService;
import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.shared.audit.PaymentAuditService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/support")
public class SupportController {

    private final SupportService supportService;
    private final AccountService accountService;
    private final StaffAuthentication staffAuthentication;
    private final PaymentAuditService auditService;

    public SupportController(
            SupportService supportService,
            AccountService accountService,
            StaffAuthentication staffAuthentication,
            PaymentAuditService auditService
    ) {
        this.supportService = supportService;
        this.accountService = accountService;
        this.staffAuthentication = staffAuthentication;
        this.auditService = auditService;
    }

    public record LoginRequest(
            String username,
            String password
    ) {}

    public record ReasonRequest(String reason) {}

    public record PaymentResponse(
            String paymentReference,
            Long customerId,
            Long walletId,
            String billerCode,
            BigDecimal amount,
            BigDecimal fee,
            String status,
            String reasonCode,
            Instant createdAt,
            Instant statusChangedAt
    ) {
        static PaymentResponse from(Payment payment) {
            return new PaymentResponse(
                    payment.getPaymentReference(),
                    payment.getCustomerId(),
                    payment.getWalletId(),
                    payment.getBillerCode(),
                    payment.getAmount(),
                    payment.getFee(),
                    payment.getStatus().name(),
                    payment.getReasonCode(),
                    payment.getCreatedAt(),
                    payment.getStatusChangedAt()
            );
        }
    }

    @PostMapping("/login")
    public Map<String, String> login(
            @RequestBody LoginRequest body,
            HttpServletRequest request
    ) {

        String actor = staffAuthentication.authenticate(
                body.username(),
                body.password()
        );

        HttpSession previous = request.getSession(false);

        if (previous != null) {
            previous.invalidate();
        }

        HttpSession session = request.getSession(true);

        session.setAttribute("staffActor", actor);
        session.setMaxInactiveInterval(30 * 60);

        return Map.of(
                "username", actor,
                "role", "SUPPORT"
        );
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {

        requireStaff(request);
        request.getSession(false).invalidate();
    }

    @GetMapping("/payments/{reference}")
    public PaymentResponse findPayment(
            @PathVariable String reference,
            HttpServletRequest request
    ) {

        requireStaff(request);

        try {
            return PaymentResponse.from(
                    supportService.findPayment(reference)
            );
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    exception.getMessage()
            );
        }
    }

    @GetMapping("/accounts/{id}/payments")
    public List<PaymentResponse> getPaymentHistory(
            @PathVariable Long id,
            HttpServletRequest request
    ) {

        requireStaff(request);

        return supportService.getPaymentHistory(id)
                .stream()
                .map(PaymentResponse::from)
                .toList();
    }

    @PostMapping("/accounts/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void blockAccount(
            @PathVariable Long id,
            @RequestBody ReasonRequest body,
            HttpServletRequest request
    ) {

        String actor = requireStaff(request);

        supportService.blockAccount(
                id,
                requireReason(body.reason()),
                actor
        );
    }

    @PostMapping("/accounts/{id}/unblock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblockAccount(
            @PathVariable Long id,
            @RequestBody ReasonRequest body,
            HttpServletRequest request
    ) {

        String actor = requireStaff(request);

        supportService.unblockAccount(
                id,
                requireReason(body.reason()),
                actor
        );
    }

    @Transactional
    @PostMapping("/accounts/{id}/verify")
    public Customer verifyAccount(
            @PathVariable Long id,
            @RequestBody ReasonRequest body,
            HttpServletRequest request
    ) {

        String actor = requireStaff(request);
        String reason = requireReason(body.reason());

        Customer customer =
                accountService.upgradeVerification(id);

        auditService.recordStaffAction(
                "VERIFY_ACCOUNT",
                actor,
                "CUSTOMER",
                id.toString(),
                reason
        );

        return customer;
    }

    private static String requireStaff(
            HttpServletRequest request
    ) {

        HttpSession session = request.getSession(false);

        if (session == null
                || !(session.getAttribute("staffActor")
                     instanceof String actor)
                || actor.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Staff privileges required"
            );
        }

        return actor;
    }

    private static String requireReason(String reason) {

        if (reason == null
                || reason.isBlank()
                || reason.length() > 255) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid reason is required"
            );
        }

        return reason.strip();
    }
}