package com.paylink.paylink.billercatalog.dto;

import com.paylink.paylink.billercatalog.domain.ServiceCategory;

public record CreateBillerRequest(
        String billerCode,
        String name,
        ServiceCategory category
) {
}
