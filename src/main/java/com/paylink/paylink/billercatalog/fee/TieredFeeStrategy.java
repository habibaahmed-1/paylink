package com.paylink.paylink.billercatalog.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class TieredFeeStrategy implements FeeCalculationStrategy {
    private final BigDecimal threshold;
    private final BigDecimal lowerTierFee;
    private final BigDecimal upperTierFee;

    public TieredFeeStrategy(BigDecimal threshold, BigDecimal lowerTierFee, BigDecimal upperTierFee) {
        this.threshold = threshold;
        this.lowerTierFee = lowerTierFee.setScale(2, RoundingMode.HALF_UP);
        this.upperTierFee = upperTierFee.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal calculateFee(BigDecimal billAmount) {
        return billAmount.compareTo(threshold) <= 0 ? lowerTierFee : upperTierFee;
    }
}
