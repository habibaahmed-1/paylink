package com.paylink.paylink.accountwallet.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;

@Service
public class WalletHistoryService {

    private final LedgerEntryRepository repository;

    public WalletHistoryService(
            LedgerEntryRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getHistory(Long walletId) {
        return repository.findByWalletId(walletId);
    }
}
