package com.paylink.paylink.shared.contracts;

import com.paylink.paylink.accountwallet.domain.WalletBalance;

import java.math.BigDecimal;

public interface WalletPort {

    WalletBalance getBalance(Long walletId);
    
    boolean holdFunds(
        Long walletId,
        BigDecimal amount,
        String paymentReference
    );

    boolean captureHeldFunds(String paymentReference);

    boolean releaseHeldFunds(String paymentReference);

    boolean creditWallet(
        Long walletId,
        BigDecimal amount,
        String reference
    );

}
