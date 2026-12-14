package com.paylink.paylink.corepayment.service;

import java.math.BigDecimal;

public record DailyLimitUsage(BigDecimal used, BigDecimal limit, BigDecimal remaining) {
}