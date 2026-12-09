package com.paylink.paylink.billercatalog.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.util.UUID;

public record BillInquiryResponse(
        String billerCode,
        UUID serviceId,
        String serviceName,
        String billerAccountRef,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal originalAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal feeAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAmount,
        boolean promotionalApplied
) {
}
