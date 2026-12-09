package com.paylink.paylink.billercatalog.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class PercentageFeeStrategy implements FeeCalculationStrategy {
    private final BigDecimal rate;
    private final BigDecimal minimumFee;

    public PercentageFeeStrategy(BigDecimal rate, BigDecimal minimumFee) {
        this.rate = rate;
        this.minimumFee = minimumFee.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal calculateFee(BigDecimal billAmount) {
        BigDecimal calculated = billAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        return calculated.max(minimumFee);
    }
}
