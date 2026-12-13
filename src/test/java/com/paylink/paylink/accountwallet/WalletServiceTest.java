package com.paylink.paylink.accountwallet;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.shared.contracts.WalletPort;

 

class WalletServiceTest {

    @Test
    
    void shouldCalculateAvailableAndHeldBalancesFromLedgerEntries() {

        // Arrange
        Long walletId = 1L;

        LedgerEntryRepository ledgerRepository =
                mock(LedgerEntryRepository.class);

        when(ledgerRepository.lockWallet(1L)).thenReturn(true);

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
        when(ledgerRepository.lockWallet(2L)).thenReturn(true);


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
        @Test
        void shouldCreditWalletByAppendingLedgerEntry() {
                LedgerEntryRepository ledgerEntryRepository =
                        mock(LedgerEntryRepository.class);
                when(ledgerEntryRepository.lockWallet(1L)).thenReturn(true);

                WalletService walletService =
                new WalletService(ledgerEntryRepository);
                Long walletId = 1L;
                BigDecimal amount = new BigDecimal("200.00");
                String reference = "CREDIT-001";

                LedgerEntry expectedEntry = new LedgerEntry(
                        walletId,
                        amount,
                        new BigDecimal("0.00"),
                        "CREDIT",
                        reference
                );

                when(ledgerEntryRepository
                        .findByReferenceAndOperationType(reference, "CREDIT"))
                        .thenReturn(Optional.empty());

                boolean result = walletService.creditWallet(
                        walletId,
                        amount,
                        reference
                );

                assertTrue(result);

                verify(ledgerEntryRepository).append(expectedEntry);
        }
        @Test
        void shouldNotCreditWalletTwiceForSameReference() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                
                
                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service = new WalletService(repository);

                BigDecimal amount = new BigDecimal("200.00");
                String reference = "CREDIT-001";

                LedgerEntry existingEntry = new LedgerEntry(
                        1L,
                        amount,
                        new BigDecimal("0.00"),
                        "CREDIT",
                        reference
                );

                when(repository.findByReferenceAndOperationType(
                        reference, "CREDIT"))
                        .thenReturn(Optional.of(existingEntry));

                boolean result = service.creditWallet(
                        1L, amount, reference
                );

                assertTrue(result);

                verify(repository, never()).append(any());
        }
        @Test
        void shouldRejectCreditWithConflictingReference() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                        
                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service = new WalletService(repository);

                String reference = "CREDIT-001";

                LedgerEntry existingEntry = new LedgerEntry(
                        1L,
                        new BigDecimal("200.00"),
                        new BigDecimal("0.00"),
                        "CREDIT",
                        reference
                );

                when(repository.findByReferenceAndOperationType(
                        reference, "CREDIT"))
                        .thenReturn(Optional.of(existingEntry));

                boolean result = service.creditWallet(
                        1L,
                        new BigDecimal("300.00"),
                        reference
                );

                assertFalse(result);

                verify(repository, never()).append(any());
        }

        @Test
        void shouldRejectInvalidCreditAmounts() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);

                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service = new WalletService(repository);

                assertFalse(service.creditWallet(
                        1L, new BigDecimal("-100.00"), "REF-1"
                ));

                assertFalse(service.creditWallet(
                        1L, new BigDecimal("0.00"), "REF-2"
                ));

                assertFalse(service.creditWallet(
                        1L, null, "REF-3"
                ));

                verify(repository, never()).append(any());
        }

        @Test
                void shouldRejectHoldWhenBalanceIsInsufficient() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service =
                        new WalletService(repository);

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.empty());

                when(repository.findByWalletId(1L))
                        .thenReturn(List.of(
                                new LedgerEntry(
                                        1L,
                                        new BigDecimal("100.00"),
                                        new BigDecimal("0.00")
                                )
                        ));

                boolean result = service.holdFunds(
                        1L,
                        new BigDecimal("300.00"),
                        "PAY-001"
                );

                assertFalse(result);

                verify(repository, never()).append(any());
        }

        @Test
        void shouldNotHoldFundsTwiceForSameReference() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);

                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service =
                        new WalletService(repository);

                LedgerEntry existingEntry = new LedgerEntry(
                        1L,
                        new BigDecimal("-300.00"),
                        new BigDecimal("300.00"),
                        "HOLD",
                        "PAY-001"
                );

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.of(existingEntry));

                boolean result = service.holdFunds(
                        1L,
                        new BigDecimal("300.00"),
                        "PAY-001"
                );

                assertTrue(result);

                verify(repository, never()).append(any());
        }

        @Test
        void shouldRejectHoldWithConflictingReference() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);

                when(repository.lockWallet(1L)).thenReturn(true);

                WalletService service =
                        new WalletService(repository);

                LedgerEntry existingEntry = new LedgerEntry(
                        1L,
                        new BigDecimal("-300.00"),
                        new BigDecimal("300.00"),
                        "HOLD",
                        "PAY-001"
                );

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.of(existingEntry));

                boolean result = service.holdFunds(
                        1L,
                        new BigDecimal("500.00"),
                        "PAY-001"
                );

                assertFalse(result);

                verify(repository, never()).append(any());
        }

        @Test
        void shouldRejectInvalidHoldAmounts() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                when(repository.lockWallet(1L)).thenReturn(true);
                WalletService service =
                        new WalletService(repository);

                assertFalse(service.holdFunds(
                        1L,
                        new BigDecimal("-100.00"),
                        "PAY-001"
                ));

                assertFalse(service.holdFunds(
                        1L,
                        BigDecimal.ZERO,
                        "PAY-002"
                ));

                assertFalse(service.holdFunds(
                        1L,
                        null,
                        "PAY-003"
                ));

                verify(repository, never()).append(any());
        }

        @Test
        void shouldHoldFundsWhenBalanceIsSufficient() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                when(repository.lockWallet(1L)).thenReturn(true);
                WalletService service =
                        new WalletService(repository);

                when(repository.findByWalletId(1L))
                        .thenReturn(List.of(
                                new LedgerEntry(
                                        1L,
                                        new BigDecimal("1000.00"),
                                        new BigDecimal("0.00")
                                )
                        ));

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.empty());

                boolean result = service.holdFunds(
                        1L,
                        new BigDecimal("300.00"),
                        "PAY-001"
                );

                assertTrue(result);

                verify(repository).append(
                        new LedgerEntry(
                                1L,
                                new BigDecimal("-300.00"),
                                new BigDecimal("300.00"),
                                "HOLD",
                                "PAY-001"
                        )
                );
        }

        @Test
        void shouldCaptureHeldFunds() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                when(repository.lockWallet(1L)).thenReturn(true);
                WalletService service =
                        new WalletService(repository);

                LedgerEntry holdEntry = new LedgerEntry(
                        1L,
                        new BigDecimal("-300.00"),
                        new BigDecimal("300.00"),
                        "HOLD",
                        "PAY-001"
                );

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.of(holdEntry));

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "CAPTURE"
                )).thenReturn(Optional.empty());

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "RELEASE"
                )).thenReturn(Optional.empty());

                boolean result = service.captureHeldFunds("PAY-001");

                assertTrue(result);

                verify(repository).append(
                        new LedgerEntry(
                                1L,
                                new BigDecimal("0.00"),
                                new BigDecimal("-300.00"),
                                "CAPTURE",
                                "PAY-001"
                        )
                );
        }

        @Test
        void shouldReleaseHeldFunds() {

                LedgerEntryRepository repository =
                        mock(LedgerEntryRepository.class);
                when(repository.lockWallet(1L)).thenReturn(true);
                WalletService service =
                        new WalletService(repository);

                LedgerEntry holdEntry = new LedgerEntry(
                        1L,
                        new BigDecimal("-300.00"),
                        new BigDecimal("300.00"),
                        "HOLD",
                        "PAY-001"
                );

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "HOLD"
                )).thenReturn(Optional.of(holdEntry));

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "CAPTURE"
                )).thenReturn(Optional.empty());

                when(repository.findByReferenceAndOperationType(
                        "PAY-001", "RELEASE"
                )).thenReturn(Optional.empty());

                boolean result =
                        service.releaseHeldFunds("PAY-001");

                assertTrue(result);

                verify(repository).append(
                        new LedgerEntry(
                                1L,
                                new BigDecimal("300.00"),
                                new BigDecimal("-300.00"),
                                "RELEASE",
                                "PAY-001"
                        )
                );
        }

        
}