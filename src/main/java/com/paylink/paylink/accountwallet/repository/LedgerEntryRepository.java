package com.paylink.paylink.accountwallet.repository;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;

import java.util.List;

public interface LedgerEntryRepository {

    List<LedgerEntry> findByWalletId(Long walletId);

}
