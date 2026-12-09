package com.paylink.paylink.billercatalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "service_fee_configs")
public class ServiceFeeConfig {

    @Id
    @Column(name = "service_id")
    private UUID serviceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy_type", nullable = false, length = 20)
    private FeeStrategyType strategyType;

    @Column(name = "fixed_amount", precision = 12, scale = 2)
    private BigDecimal fixedAmount;

    @Column(name = "percentage_rate", precision = 8, scale = 4)
    private BigDecimal percentageRate;

    @Column(name = "minimum_fee", precision = 12, scale = 2)
    private BigDecimal minimumFee;

    @Column(name = "tier_threshold", precision = 12, scale = 2)
    private BigDecimal tierThreshold;

    @Column(name = "lower_tier_fee", precision = 12, scale = 2)
    private BigDecimal lowerTierFee;

    @Column(name = "upper_tier_fee", precision = 12, scale = 2)
    private BigDecimal upperTierFee;

    @Column(name = "agent_commission_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal agentCommissionRate = BigDecimal.ZERO;

    @Column(name = "promo_start")
    private Instant promoStart;

    @Column(name = "promo_end")
    private Instant promoEnd;

    protected ServiceFeeConfig() {
    }

    public ServiceFeeConfig(UUID serviceId, FeeStrategyType strategyType) {
        this.serviceId = serviceId;
        this.strategyType = strategyType;
    }

    public static ServiceFeeConfig fixed(UUID serviceId, BigDecimal fixedAmount, BigDecimal agentCommissionRate) {
        ServiceFeeConfig cfg = new ServiceFeeConfig(serviceId, FeeStrategyType.FIXED);
        cfg.fixedAmount = fixedAmount;
        cfg.agentCommissionRate = agentCommissionRate != null ? agentCommissionRate : BigDecimal.ZERO;
        return cfg;
    }

    public static ServiceFeeConfig percentage(UUID serviceId, BigDecimal rate, BigDecimal minimumFee, BigDecimal agentCommissionRate) {
        ServiceFeeConfig cfg = new ServiceFeeConfig(serviceId, FeeStrategyType.PERCENTAGE);
        cfg.percentageRate = rate;
        cfg.minimumFee = minimumFee;
        cfg.agentCommissionRate = agentCommissionRate != null ? agentCommissionRate : BigDecimal.ZERO;
        return cfg;
    }

    public static ServiceFeeConfig tiered(UUID serviceId, BigDecimal threshold, BigDecimal lowerFee, BigDecimal upperFee, BigDecimal agentCommissionRate) {
        ServiceFeeConfig cfg = new ServiceFeeConfig(serviceId, FeeStrategyType.TIERED);
        cfg.tierThreshold = threshold;
        cfg.lowerTierFee = lowerFee;
        cfg.upperTierFee = upperFee;
        cfg.agentCommissionRate = agentCommissionRate != null ? agentCommissionRate : BigDecimal.ZERO;
        return cfg;
    }

    public UUID getServiceId() { return serviceId; }
    public FeeStrategyType getStrategyType() { return strategyType; }
    public BigDecimal getFixedAmount() { return fixedAmount; }
    public BigDecimal getPercentageRate() { return percentageRate; }
    public BigDecimal getMinimumFee() { return minimumFee; }
    public BigDecimal getTierThreshold() { return tierThreshold; }
    public BigDecimal getLowerTierFee() { return lowerTierFee; }
    public BigDecimal getUpperTierFee() { return upperTierFee; }
    public BigDecimal getAgentCommissionRate() { return agentCommissionRate; }
    public Instant getPromoStart() { return promoStart; }
    public Instant getPromoEnd() { return promoEnd; }

    public void setStrategyType(FeeStrategyType strategyType) { this.strategyType = strategyType; }
    public void setFixedAmount(BigDecimal fixedAmount) { this.fixedAmount = fixedAmount; }
    public void setPercentageRate(BigDecimal percentageRate) { this.percentageRate = percentageRate; }
    public void setMinimumFee(BigDecimal minimumFee) { this.minimumFee = minimumFee; }
    public void setTierThreshold(BigDecimal tierThreshold) { this.tierThreshold = tierThreshold; }
    public void setLowerTierFee(BigDecimal lowerTierFee) { this.lowerTierFee = lowerTierFee; }
    public void setUpperTierFee(BigDecimal upperTierFee) { this.upperTierFee = upperTierFee; }
    public void setAgentCommissionRate(BigDecimal agentCommissionRate) { this.agentCommissionRate = agentCommissionRate; }
    public void setPromoWindow(Instant promoStart, Instant promoEnd) {
        this.promoStart = promoStart;
        this.promoEnd = promoEnd;
    }
}
