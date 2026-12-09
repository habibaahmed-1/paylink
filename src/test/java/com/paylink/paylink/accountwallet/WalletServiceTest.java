package com.paylink.paylink.accountwallet;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WalletServiceTest {

    @Test
    void shouldCalculateAvailableAndHeldBalancesFromLedgerEntries() {

        // Arrange
        Long walletId = 1L;

        LedgerEntryRepository ledgerRepository =
                mock(LedgerEntryRepository.class);

        List<LedgerEntry> entries = List.of(
                new LedgerEntry(
                        walletId,
                        new BigDecimal("1000.00"),
                        new BigDecimal("0.00")
                ),
                new LedgerEntry(
                        walletId,
                        new BigDecimal("-352.50"),
                        new BigDecimal("352.50")
                )
        );

        when(ledgerRepository.findByWalletId(walletId))
                .thenReturn(entries);

        WalletPort walletService =
                new WalletService(ledgerRepository);

        // Act
        WalletBalance balance =
                walletService.getBalance(walletId);

        // Assert
        assertEquals(
                new BigDecimal("647.50"),
                balance.availableBalance()
        );

        assertEquals(
                new BigDecimal("352.50"),
                balance.heldBalance()
        );
    }

    @Test
    void shouldReturnZeroBalancesWhenLedgerIsEmpty() {

        // Arrange
        Long walletId = 2L;

        LedgerEntryRepository ledgerRepository =
                mock(LedgerEntryRepository.class);

        when(ledgerRepository.findByWalletId(walletId))
                .thenReturn(List.of());

        WalletPort walletService =
                new WalletService(ledgerRepository);

        // Act
        WalletBalance balance =
                walletService.getBalance(walletId);

        // Assert
        assertEquals(
                new BigDecimal("0.00"),
                balance.availableBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                balance.heldBalance()
        );
    }
}