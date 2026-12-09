package com.paylink.paylink.shared.contracts;

import java.math.BigDecimal;
import java.util.UUID;

public interface FeePort {
    BigDecimal calculateFee(UUID serviceId, BigDecimal billAmount);
    BigDecimal calculateCommission(UUID serviceId, BigDecimal feeAmount);
}
