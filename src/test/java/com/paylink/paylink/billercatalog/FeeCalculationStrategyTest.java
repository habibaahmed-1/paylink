package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.FeeBreakdown;
import com.paylink.paylink.billercatalog.fee.FeeCalculationStrategy;
import com.paylink.paylink.billercatalog.fee.FixedFeeStrategy;
import com.paylink.paylink.billercatalog.fee.PercentageFeeStrategy;
import com.paylink.paylink.billercatalog.fee.PromotionalFeeDecorator;
import com.paylink.paylink.billercatalog.fee.TieredFeeStrategy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FeeCalculationStrategyTest {

    @Test
    void fixedFeeStrategy_returnsFlatFeeForElectricityAndWater() {
        FeeCalculationStrategy strategy = new FixedFeeStrategy(new BigDecimal("2.50"));

        assertEquals(new BigDecimal("2.50"), strategy.calculateFee(new BigDecimal("350.00")));
        assertEquals(new BigDecimal("2.50"), strategy.calculateFee(new BigDecimal("10.00")));
    }

    @Test
    void percentageFeeStrategy_enforcesMinimumFeeForMobileTopUp() {
        FeeCalculationStrategy strategy = new PercentageFeeStrategy(
                new BigDecimal("0.015"),
                new BigDecimal("1.00")
        );

        assertEquals(new BigDecimal("1.00"), strategy.calculateFee(new BigDecimal("50.00")));
        assertEquals(new BigDecimal("3.00"), strategy.calculateFee(new BigDecimal("200.00")));
    }

    @Test
    void tieredFeeStrategy_appliesCorrectTierForInternetBills() {
        FeeCalculationStrategy strategy = new TieredFeeStrategy(
                new BigDecimal("200.00"),
                new BigDecimal("2.00"),
                new BigDecimal("4.00")
        );

        assertEquals(new BigDecimal("2.00"), strategy.calculateFee(new BigDecimal("150.00")));
        assertEquals(new BigDecimal("2.00"), strategy.calculateFee(new BigDecimal("200.00")));
        assertEquals(new BigDecimal("4.00"), strategy.calculateFee(new BigDecimal("200.01")));
    }

    @Test
    void promotionalFee_waivesFeeOnlyDuringActivePromotionWindow() {
        FeeCalculationStrategy baseStrategy = new FixedFeeStrategy(new BigDecimal("2.50"));
        Instant now = Instant.now();

        FeeCalculationStrategy activePromo = new PromotionalFeeDecorator(
                baseStrategy,
                now.minus(1, ChronoUnit.DAYS),
                now.plus(1, ChronoUnit.DAYS)
        );
        FeeCalculationStrategy expiredPromo = new PromotionalFeeDecorator(
                baseStrategy,
                now.minus(5, ChronoUnit.DAYS),
                now.minus(1, ChronoUnit.DAYS)
        );

        assertEquals(new BigDecimal("0.00"), activePromo.calculateFee(new BigDecimal("350.00")));
        assertEquals(new BigDecimal("2.50"), expiredPromo.calculateFee(new BigDecimal("350.00")));
    }

    @Test
    void feeBreakdown_calculatesFortyPercentAgentCommissionWhenAgentInvolved() {
        FeeBreakdown customerTx = FeeBreakdown.fromFee(new BigDecimal("2.50"), false);
        assertEquals(new BigDecimal("2.50"), customerTx.serviceFee());
        assertEquals(new BigDecimal("0.00"), customerTx.agentCommission());

        FeeBreakdown agentTx = FeeBreakdown.fromFee(new BigDecimal("2.50"), true);
        assertEquals(new BigDecimal("2.50"), agentTx.serviceFee());
        assertEquals(new BigDecimal("1.00"), agentTx.agentCommission());
    }
}
