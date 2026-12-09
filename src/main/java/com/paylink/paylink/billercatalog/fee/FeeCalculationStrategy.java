package com.paylink.paylink.billercatalog.fee;

import java.math.BigDecimal;

public interface FeeCalculationStrategy {
    BigDecimal calculateFee(BigDecimal billAmount);
}
