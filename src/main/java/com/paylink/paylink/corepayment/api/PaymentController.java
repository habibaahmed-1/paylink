package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import com.paylink.paylink.corepayment.service.InitiatePaymentCommand;
import com.paylink.paylink.corepayment.service.InitiatePaymentResult;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentService;
import com.paylink.paylink.integration.service.PaymentNotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class PaymentController {

    private static final String CUSTOMER_HEADER = "X-Customer-Id";
    private static final String KEY_HEADER = "Idempotency-Key";

    private final PaymentService paymentService;
    private final PaymentQueryService queryService;

    public PaymentController(PaymentService paymentService, PaymentQueryService queryService) {
        this.paymentService = paymentService;
        this.queryService = queryService;
    }

    @PostMapping("/api/payments")
    public ResponseEntity<PaymentResponse> initiate(
            @RequestHeader(value = CUSTOMER_HEADER, required = false) Long customerId,
            @RequestHeader(value = KEY_HEADER, required = false) String idempotencyKey,
            @RequestBody PaymentRequest request) {

        if (customerId == null) {
            return failure(401, "UNAUTHORIZED", "Customer identity is missing");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return failure(400, "MISSING_IDEMPOTENCY_KEY", "Idempotency-Key header is required");
        }

        Map<String, String> fields = request.fields() == null ? Map.of() : request.fields();
        InitiatePaymentCommand command = new InitiatePaymentCommand(
                request.walletId(),
                customerId,
                idempotencyKey,
                request.serviceId(),
                request.billerAccountRef(),
                request.amount(),
                fields,
                resolveRecipient(request, fields),
                Boolean.TRUE.equals(request.agent()),
                request.agentWalletId() != null ? request.agentWalletId() : request.walletId());

        InitiatePaymentResult result = paymentService.initiatePayment(command);
        Payment payment = result.payment();

        if (!result.isAccepted()) {
            return ResponseEntity.status(httpStatusFor(result.reasonCode()))
                    .body(PaymentResponse.of(payment, false, result.reasonCode(), "Payment was not accepted"));
        }
        PaymentStatus status = payment.getStatus();
        if (status == PaymentStatus.UNKNOWN) {
            return ResponseEntity.status(202).body(PaymentResponse.of(payment, false, "BILLER_TIMEOUT",
                    "The final result is not known yet. Your funds stay held until it is confirmed"));
        }
        if (status == PaymentStatus.FAILED || status == PaymentStatus.REFUNDED) {
            return ResponseEntity.status(422).body(PaymentResponse.of(payment, false, "BILLER_REJECTED",
                    "The biller refused the payment. Your funds are released"));
        }
        return ResponseEntity.ok(PaymentResponse.of(payment, true, "OK", "Payment accepted"));
    }

    @GetMapping("/api/payments/{reference}")
    public ResponseEntity<PaymentResponse> status(
            @RequestHeader(value = CUSTOMER_HEADER, required = false) Long customerId,
            @PathVariable String reference) {

        if (customerId == null) {
            return failure(401, "UNAUTHORIZED", "Customer identity is missing");
        }
        return queryService.getPaymentStatus(reference)
                .filter(payment -> customerId.equals(payment.getCustomerId()))
                .map(payment -> ResponseEntity.ok(PaymentResponse.of(payment, true, "OK", "Payment found")))
                .orElseGet(() -> failure(404, "PAYMENT_NOT_FOUND", "Payment not found"));
    }

    @GetMapping("/api/wallets/{walletId}/payments")
    public ResponseEntity<?> history(
            @RequestHeader(value = CUSTOMER_HEADER, required = false) Long customerId,
            @PathVariable Long walletId) {

        if (customerId == null) {
            return failure(401, "UNAUTHORIZED", "Customer identity is missing");
        }
        List<PaymentResponse> payments = queryService.getPaymentHistory(walletId).stream()
                .filter(payment -> customerId.equals(payment.getCustomerId()))
                .map(payment -> PaymentResponse.of(payment, true, "OK", ""))
                .toList();
        return ResponseEntity.ok(new PaymentListResponse(true, "OK", payments));
    }

    @ExceptionHandler(ServiceDisabledException.class)
    public ResponseEntity<PaymentResponse> serviceDisabled(ServiceDisabledException e) {
        return failure(422, "SERVICE_DISABLED", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<PaymentResponse> invalidInput(IllegalArgumentException e) {
        return failure(400, "INVALID_AMOUNT", e.getMessage());
    }

    private static int httpStatusFor(String reasonCode) {
        return switch (reasonCode) {
            case "DUPLICATE_CONFLICT" -> 409;
            case "ACCOUNT_BLOCKED" -> 403;
            default -> 422;
        };
    }

    private static ResponseEntity<PaymentResponse> failure(int httpStatus, String code, String message) {
        return ResponseEntity.status(httpStatus).body(PaymentResponse.error(code, message));
    }

    private static PaymentNotificationService.Recipient resolveRecipient(
            PaymentRequest request, Map<String, String> fields) {
        String mobile = request.mobileNumber();
        if ((mobile == null || mobile.isBlank()) && fields != null) {
            mobile = fields.get("phoneNumber");
        }
        String pushToken = request.pushToken();
        boolean guest = Boolean.TRUE.equals(request.guest());
        if ((mobile == null || mobile.isBlank()) && (pushToken == null || pushToken.isBlank())) {
            return null;
        }
        return new PaymentNotificationService.Recipient(mobile, guest ? null : pushToken, guest);
    }
}