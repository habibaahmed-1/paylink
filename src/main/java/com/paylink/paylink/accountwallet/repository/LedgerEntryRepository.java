package com.paylink.paylink.accountwallet.repository;

import java.util.List;
import java.util.Optional;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;

public interface LedgerEntryRepository {

    List<LedgerEntry> findByWalletId(Long walletId);

    void append(LedgerEntry entry);

    Optional<LedgerEntry> findByReferenceAndOperationType(
            String reference,
            String operationType
    );

    boolean lockWallet(Long walletId);
}
