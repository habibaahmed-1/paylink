package com.paylink.paylink.billercatalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "system_limit_configs")
public class SystemLimitConfig {

    public static final String DEFAULT_ID = "DEFAULT";

    @Id
    @Column(length = 30)
    private String id = DEFAULT_ID;

    @Column(name = "daily_limit_basic", nullable = false, precision = 12, scale = 2)
    private BigDecimal dailyLimitBasic;

    @Column(name = "daily_limit_verified", nullable = false, precision = 12, scale = 2)
    private BigDecimal dailyLimitVerified;

    @Column(name = "min_payment_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal minPaymentAmount;

    @Column(name = "max_payment_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal maxPaymentAmount;

    @Column(name = "velocity_max_payments", nullable = false)
    private int velocityMaxPayments;

    @Column(name = "velocity_window_seconds", nullable = false)
    private int velocityWindowSeconds;

    @Column(name = "velocity_block_minutes", nullable = false)
    private int velocityBlockMinutes;

    protected SystemLimitConfig() {
    }

    public SystemLimitConfig(BigDecimal dailyLimitBasic,
                             BigDecimal dailyLimitVerified,
                             BigDecimal minPaymentAmount,
                             BigDecimal maxPaymentAmount,
                             int velocityMaxPayments,
                             int velocityWindowSeconds,
                             int velocityBlockMinutes) {
        this.id = DEFAULT_ID;
        this.dailyLimitBasic = dailyLimitBasic;
        this.dailyLimitVerified = dailyLimitVerified;
        this.minPaymentAmount = minPaymentAmount;
        this.maxPaymentAmount = maxPaymentAmount;
        this.velocityMaxPayments = velocityMaxPayments;
        this.velocityWindowSeconds = velocityWindowSeconds;
        this.velocityBlockMinutes = velocityBlockMinutes;
    }

    public static SystemLimitConfig defaults() {
        return new SystemLimitConfig(
                new BigDecimal("5000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("5.00"),
                new BigDecimal("10000.00"),
                5,
                60,
                10
        );
    }

    public String getId() { return id; }
    public BigDecimal getDailyLimitBasic() { return dailyLimitBasic; }
    public BigDecimal getDailyLimitVerified() { return dailyLimitVerified; }
    public BigDecimal getMinPaymentAmount() { return minPaymentAmount; }
    public BigDecimal getMaxPaymentAmount() { return maxPaymentAmount; }
    public int getVelocityMaxPayments() { return velocityMaxPayments; }
    public int getVelocityWindowSeconds() { return velocityWindowSeconds; }
    public int getVelocityBlockMinutes() { return velocityBlockMinutes; }
}
