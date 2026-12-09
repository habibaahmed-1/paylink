package com.paylink.paylink.billercatalog.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateServiceRequest(
        UUID serviceId,
        String billerCode,
        String name,
        String requiredInputField,
        BigDecimal minAmount,
        BigDecimal maxAmount
) {
}
