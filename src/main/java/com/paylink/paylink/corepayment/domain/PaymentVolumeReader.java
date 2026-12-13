package com.paylink.paylink.corepayment.domain;

import java.math.BigDecimal;
import java.time.Instant;

public interface PaymentVolumeReader {

    BigDecimal totalCountedAmountSince(Long walletId, Instant since);
}