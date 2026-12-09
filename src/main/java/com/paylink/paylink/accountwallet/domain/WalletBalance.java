package com.paylink.paylink.accountwallet.domain;

import java.math.BigDecimal;

public record WalletBalance(
    BigDecimal availableBalance,
    BigDecimal heldBalance
) {
    
}
