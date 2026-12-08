package com.paylink.paylink.wallet;

import java.util.List;

public interface LedgerEntryRepository {

    List<LedgerEntry> findByWalletId(Long walletId);

}
