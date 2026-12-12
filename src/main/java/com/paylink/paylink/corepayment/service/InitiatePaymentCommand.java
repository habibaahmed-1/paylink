package com.paylink.paylink.corepayment.service;

import java.math.BigDecimal;
import java.util.UUID;

public record InitiatePaymentCommand(Long walletId, UUID serviceId, BigDecimal amount) {
}