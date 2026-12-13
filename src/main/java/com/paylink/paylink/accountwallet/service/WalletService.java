package com.paylink.paylink.accountwallet.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.shared.contracts.WalletPort;

@Service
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
    @Transactional
    public boolean holdFunds(
            Long walletId,
            BigDecimal amount,
            String paymentReference
    ) {

        if (amount == null || amount.signum() <= 0) {
            return false;
        }

        if (walletId == null || paymentReference == null
                || paymentReference.isBlank()) {
            return false;
        }
        if (!ledgerRepository.lockWallet(walletId)) {
            return false;
        }

        Optional<LedgerEntry> existingEntry =
                ledgerRepository.findByReferenceAndOperationType(
                        paymentReference, "HOLD"
                );

        if (existingEntry.isPresent()) {

            LedgerEntry entry = existingEntry.get();

            return entry.walletId().equals(walletId)
                    && entry.heldDelta().compareTo(amount) == 0;
        }

        WalletBalance balance = getBalance(walletId);

        if (balance.availableBalance().compareTo(amount) < 0) {
            return false;
        }

        LedgerEntry entry = new LedgerEntry(
                walletId,
                amount.negate(),
                amount,
                "HOLD",
                paymentReference
        );

        ledgerRepository.append(entry);

        return true;
    }

  
    @Override
    @Transactional
    public boolean captureHeldFunds(String paymentReference) {

        if (paymentReference == null
                || paymentReference.isBlank()) {
            return false;
        }

        Optional<LedgerEntry> holdEntry =
                ledgerRepository.findByReferenceAndOperationType(
                        paymentReference, "HOLD"
                );

        if (holdEntry.isEmpty()) {
            return false;
        }
        if (!ledgerRepository.lockWallet(
                holdEntry.get().walletId())) {
            return false;
        }

        if (ledgerRepository.findByReferenceAndOperationType(
                paymentReference, "RELEASE"
        ).isPresent()) {
            return false;
        }

        if (ledgerRepository.findByReferenceAndOperationType(
                paymentReference, "CAPTURE"
        ).isPresent()) {
            return true;
        }

        LedgerEntry hold = holdEntry.get();

        LedgerEntry captureEntry = new LedgerEntry(
                hold.walletId(),
                ZERO_BALANCE,
                hold.heldDelta().negate(),
                "CAPTURE",
                paymentReference
        );

        ledgerRepository.append(captureEntry);

        return true;
    }

   @Override
    @Transactional
    public boolean releaseHeldFunds(String paymentReference) {

        if (paymentReference == null
                || paymentReference.isBlank()) {
            return false;
        }

        Optional<LedgerEntry> holdEntry =
                ledgerRepository.findByReferenceAndOperationType(
                        paymentReference, "HOLD"
                );

        if (holdEntry.isEmpty()) {
            return false;
        }
        if (!ledgerRepository.lockWallet(
                holdEntry.get().walletId())) {
            return false;
        }

        if (ledgerRepository.findByReferenceAndOperationType(
                paymentReference, "CAPTURE"
        ).isPresent()) {
            return false;
        }

        if (ledgerRepository.findByReferenceAndOperationType(
                paymentReference, "RELEASE"
        ).isPresent()) {
            return true;
        }

        LedgerEntry hold = holdEntry.get();

        LedgerEntry releaseEntry = new LedgerEntry(
                hold.walletId(),
                hold.heldDelta(),
                hold.heldDelta().negate(),
                "RELEASE",
                paymentReference
        );

        ledgerRepository.append(releaseEntry);

        return true;
    }

    @Override
    @Transactional
    public boolean creditWallet(
            Long walletId,
            BigDecimal amount,
            String reference
    ) {

        if (amount == null || amount.signum() <= 0) {
            return false;
        }

        if (walletId == null || reference == null
                || reference.isBlank()) {
            return false;
        }
        if (!ledgerRepository.lockWallet(walletId)) {
            return false;
        }

        Optional<LedgerEntry> existingEntry =
                ledgerRepository
                        .findByReferenceAndOperationType(
                                reference, "CREDIT"
                        );

        if (existingEntry.isPresent()) {

            LedgerEntry entry = existingEntry.get();

            return entry.walletId().equals(walletId)
                    && entry.availableDelta()
                            .compareTo(amount) == 0;
        }

        LedgerEntry entry = new LedgerEntry(
                walletId,
                amount,
                new BigDecimal("0.00"),
                "CREDIT",
                reference
        );

        ledgerRepository.append(entry);

        return true;
    }
}