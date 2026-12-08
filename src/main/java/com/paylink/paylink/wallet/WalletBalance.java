package com.paylink.paylink.wallet;

import java.math.BigDecimal;

public record WalletBalance(
    BigDecimal availableBalance,
    BigDecimal heldBalance
) {
    
}
