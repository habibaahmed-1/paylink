package com.paylink.paylink.wallet;

import java.math.BigDecimal;

public class WalletService implements WalletPort {

    private final LedgerEntryRepository ledgerRepository;

    public WalletService(LedgerEntryRepository ledgerRepository) {
        this.ledgerRepository = ledgerRepository;
    }

    @Override
    public WalletBalance getBalance(Long walletId) {
        return new WalletBalance(
            new BigDecimal("0.00"),
            new BigDecimal("0.00")
        );
    }

    @Override
    public boolean holdFunds(
        Long walletId,
        BigDecimal amount,
        String paymentReference
    ) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    @Override
    public boolean captureHeldFunds(String paymentReference) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    @Override
    public boolean releaseHeldFunds(String paymentReference) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    @Override
    public boolean creditWallet(
        Long walletId,
        BigDecimal amount,
        String reference
    ) {
        throw new UnsupportedOperationException("Not implemented yet");
    }
}