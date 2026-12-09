package com.paylink.paylink.billercatalog.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class FixedFeeStrategy implements FeeCalculationStrategy {
    private final BigDecimal fixedAmount;

    public FixedFeeStrategy(BigDecimal fixedAmount) {
        this.fixedAmount = fixedAmount.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal calculateFee(BigDecimal billAmount) {
        return fixedAmount;
    }
}
