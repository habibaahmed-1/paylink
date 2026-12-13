package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class InMemoryLedgerEntryRepository implements LedgerEntryRepository {

    private final List<LedgerEntry> entries = new ArrayList<>();

    @Override
    public List<LedgerEntry> findByWalletId(Long walletId) {
        return entries.stream().filter(e -> e.walletId().equals(walletId)).toList();
    }

    @Override
    public void append(LedgerEntry entry) {
        entries.add(entry);
    }

    @Override
    public Optional<LedgerEntry> findByReferenceAndOperationType(String reference, String operationType) {
        return entries.stream()
                .filter(e -> reference.equals(e.reference()) && operationType.equals(e.operationType()))
                .findFirst();
    }

    @Override
    public boolean lockWallet(Long walletId) {
        return true;
    }

    public int size() {
        return entries.size();
    }
}