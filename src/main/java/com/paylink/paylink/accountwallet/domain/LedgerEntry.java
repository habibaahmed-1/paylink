package com.paylink.paylink.accountwallet.domain;

import java.math.BigDecimal;

public record LedgerEntry(
        Long walletId,
        BigDecimal availableDelta,
        BigDecimal heldDelta,
        String operationType,
        String reference
) {

    public LedgerEntry(
            Long walletId,
            BigDecimal availableDelta,
            BigDecimal heldDelta
    ) {
        this(walletId, availableDelta, heldDelta, null, null);
    }
}