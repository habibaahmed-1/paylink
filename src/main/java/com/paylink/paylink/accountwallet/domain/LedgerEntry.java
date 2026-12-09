package com.paylink.paylink.accountwallet.domain;

import java.math.BigDecimal;

public record LedgerEntry(
    Long walletId,
    BigDecimal availableDelta,
    BigDecimal heldDelta
) {
}