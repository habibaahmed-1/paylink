package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.service.DailyLimitUsageService;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentInsightsController {

    private final PaymentQueryService queryService;
    private final DailyLimitUsageService usageService;

    public PaymentInsightsController(PaymentQueryService queryService, DailyLimitUsageService usageService) {
        this.queryService = queryService;
        this.usageService = usageService;
    }

    @GetMapping("/api/wallets/{walletId}/payments/summary")
    public ResponseEntity<?> summary(
            @RequestHeader(value = "X-Customer-Id", required = false) Long customerId,
            @PathVariable Long walletId) {
        if (customerId == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(ApiData.ok(queryService.getPaymentSummary(walletId, customerId)));
    }

    @GetMapping("/api/wallets/{walletId}/daily-limit-usage")
    public ResponseEntity<?> dailyLimitUsage(
            @RequestHeader(value = "X-Customer-Id", required = false) Long customerId,
            @PathVariable Long walletId) {
        if (customerId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(ApiData.ok(usageService.getDailyLimitUsage(customerId, walletId)));
        } catch (IllegalArgumentException customerNotFound) {
            return ResponseEntity.status(404)
                    .body(PaymentResponse.error("CUSTOMER_NOT_FOUND", "Customer not found"));
        }
    }

    private static ResponseEntity<PaymentResponse> unauthorized() {
        return ResponseEntity.status(401)
                .body(PaymentResponse.error("UNAUTHORIZED", "Customer identity is missing"));
    }
}