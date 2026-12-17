package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.service.RefundRequestService;
import com.paylink.paylink.corepayment.service.RefundResult;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;

@RestController
public class RefundController {

    private final RefundRequestService refundService;
    private final PaymentAuditService auditService;

    public RefundController(RefundRequestService refundService, PaymentAuditService auditService) {
        this.refundService = refundService;
        this.auditService = auditService;
    }

    public record CreateRefundRequest(String reason) {
    }

    public record DecisionRequest(String note) {
    }

    public record RefundResponse(
            boolean success,
            String code,
            String refundReference,
            String paymentReference,
            BigDecimal amount,
            String status,
            String decidedBy,
            String decisionNote,
            Instant createdAt,
            Instant decidedAt
    ) {
        static RefundResponse ok(RefundRequest request) {
            return new RefundResponse(
                    true,
                    "OK",
                    request.getRefundReference(),
                    request.getPaymentReference(),
                    request.getAmount(),
                    request.getStatus().name(),
                    request.getDecidedBy(),
                    request.getDecisionNote(),
                    request.getCreatedAt(),
                    request.getDecidedAt()
            );
        }

        static RefundResponse error(String code) {
            return new RefundResponse(false, code, null, null, null, null, null, null, null, null);
        }
    }

    @PostMapping("/api/payments/{reference}/refunds")
    public ResponseEntity<RefundResponse> requestRefund(
            @RequestHeader(value = "X-Customer-Id", required = false) Long customerId,
            @PathVariable String reference,
            @RequestBody(required = false) CreateRefundRequest body) {
        if (customerId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(RefundResponse.error("UNAUTHORIZED"));
        }
        String reason = body != null && body.reason() != null ? body.reason() : "Customer refund request";
        RefundResult result = refundService.requestCompletedRefund(reference, customerId, reason);
        if (!result.isSuccess()) {
            return ResponseEntity.status(statusFor(result.reasonCode()))
                    .body(RefundResponse.error(result.reasonCode()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(RefundResponse.ok(result.request()));
    }

    @Transactional
    @PostMapping("/api/support/refunds/{refundReference}/approve")
    public ResponseEntity<RefundResponse> approveRefund(
            @PathVariable String refundReference,
            HttpServletRequest request) {
        String actor = requireStaff(request);
        RefundResult result = refundService.approveRefund(refundReference, actor);
        if (!result.isSuccess()) {
            return ResponseEntity.status(statusFor(result.reasonCode()))
                    .body(RefundResponse.error(result.reasonCode()));
        }
        auditService.recordStaffAction(
                "APPROVE_REFUND",
                actor,
                "REFUND_REQUEST",
                refundReference,
                "Approved refund for payment " + result.request().getPaymentReference()
        );
        return ResponseEntity.ok(RefundResponse.ok(result.request()));
    }

    @Transactional
    @PostMapping("/api/support/refunds/{refundReference}/reject")
    public ResponseEntity<RefundResponse> rejectRefund(
            @PathVariable String refundReference,
            @RequestBody(required = false) DecisionRequest body,
            HttpServletRequest request) {
        String actor = requireStaff(request);
        String note = body != null && body.note() != null && !body.note().isBlank()
                ? body.note().strip()
                : "Rejected by support";
        RefundResult result = refundService.rejectRefund(refundReference, actor, note);
        if (!result.isSuccess()) {
            return ResponseEntity.status(statusFor(result.reasonCode()))
                    .body(RefundResponse.error(result.reasonCode()));
        }
        auditService.recordStaffAction(
                "REJECT_REFUND",
                actor,
                "REFUND_REQUEST",
                refundReference,
                note
        );
        return ResponseEntity.ok(RefundResponse.ok(result.request()));
    }

    private static HttpStatus statusFor(String code) {
        return switch (code) {
            case "PAYMENT_NOT_FOUND", "REFUND_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "DUPLICATE_CONFLICT" -> HttpStatus.CONFLICT;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
    }

    private static String requireStaff(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null
                || !(session.getAttribute("staffActor") instanceof String actor)
                || actor.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff privileges required");
        }
        return actor;
    }
}
