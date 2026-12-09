package com.paylink.paylink.accountwallet.service;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.math.BigDecimal;

public class WalletService implements WalletPort {

    private static final BigDecimal ZERO_BALANCE =
        new BigDecimal("0.00");

    private final LedgerEntryRepository ledgerRepository;

    public WalletService(LedgerEntryRepository ledgerRepository) {
        this.ledgerRepository = ledgerRepository;
    }
    @Override
    public WalletBalance getBalance(Long walletId) {

        BigDecimal availableBalance = ZERO_BALANCE;
        BigDecimal heldBalance = ZERO_BALANCE;

        for (LedgerEntry entry : ledgerRepository.findByWalletId(walletId)) {

            availableBalance = availableBalance.add(entry.availableDelta());

            heldBalance = heldBalance.add(entry.heldDelta());
        }

        return new WalletBalance(availableBalance, heldBalance);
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