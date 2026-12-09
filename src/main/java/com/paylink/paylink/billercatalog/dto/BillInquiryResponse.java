package com.paylink.paylink.billercatalog.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record BillInquiryResponse(
        String billerCode,
        UUID serviceId,
        String serviceName,
        String billerAccountRef,
        BigDecimal originalAmount,
        BigDecimal feeAmount,
        BigDecimal totalAmount,
        boolean promotionalApplied
) {
}
