package com.paylink.paylink.billercatalog.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

public class PromotionalFeeDecorator implements FeeCalculationStrategy {
    private final FeeCalculationStrategy delegate;
    private final Instant promoStart;
    private final Instant promoEnd;

    public PromotionalFeeDecorator(FeeCalculationStrategy delegate, Instant promoStart, Instant promoEnd) {
        this.delegate = delegate;
        this.promoStart = promoStart;
        this.promoEnd = promoEnd;
    }

    @Override
    public BigDecimal calculateFee(BigDecimal billAmount) {
        Instant now = Instant.now();
        boolean isPromoActive = !now.isBefore(promoStart) && !now.isAfter(promoEnd);
        if (isPromoActive) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return delegate.calculateFee(billAmount);
    }
}
