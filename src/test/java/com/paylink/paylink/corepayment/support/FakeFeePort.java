package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.shared.contracts.FeePort;

import java.math.BigDecimal;
import java.util.UUID;

public class FakeFeePort implements FeePort {

    public BigDecimal fee = new BigDecimal("2.50");
    public UUID askedService;
    public BigDecimal askedAmount;

    @Override
    public BigDecimal calculateFee(UUID serviceId, BigDecimal billAmount) {
        askedService = serviceId;
        askedAmount = billAmount;
        return fee;
    }

    @Override
    public BigDecimal calculateCommission(UUID serviceId, BigDecimal feeAmount) {
        return BigDecimal.ZERO;
    }
}