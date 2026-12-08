package com.paylink.paylink.wallet;

import java.math.BigDecimal;

public record LedgerEntry(
    Long walletId,
    BigDecimal availableDelta,
    BigDecimal heldDelta
) {
}