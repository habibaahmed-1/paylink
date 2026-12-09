package com.paylink.paylink.billercatalog.dto;

import java.util.Map;
import java.util.UUID;

public record BillInquiryRequest(
        UUID serviceId,
        Map<String, String> fields
) {
}
