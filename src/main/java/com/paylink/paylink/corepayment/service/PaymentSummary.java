package com.paylink.paylink.corepayment.service;

import java.math.BigDecimal;

public record PaymentSummary(
        Long walletId,
        int totalCount,
        int completedCount,
        BigDecimal completedAmount,
        int inProgressCount,
        int failedCount,
        int rejectedCount) {
}