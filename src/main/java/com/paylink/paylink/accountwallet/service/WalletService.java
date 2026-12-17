package com.paylink.paylink.accountwallet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.LedgerEntryRepository;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import com.paylink.paylink.shared.contracts.WalletPort;
@Service
public class WalletService implements WalletPort {

    private static final BigDecimal ZERO_BALANCE =
        new BigDecimal("0.00");

    private final LedgerEntryRepository ledgerRepository;

    
    private final PaymentAuditService auditService;

    public WalletService(LedgerEntryRepository ledgerRepository) {
        this(ledgerRepository, null);
    }

    @Autowired
    public WalletService(
            LedgerEntryRepository ledgerRepository,
            PaymentAuditService auditService
    ) {
        this.ledgerRepository = ledgerRepository;
        this.auditService = auditService;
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
        auditMovement("HOLD", walletId, amount, paymentReference);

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
        auditMovement(
        "CAPTURE",
        hold.walletId(),
        hold.heldDelta(),
        paymentReference
);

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
        auditMovement(
        "RELEASE",
        hold.walletId(),
        hold.heldDelta(),
        paymentReference
);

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
        auditMovement("CREDIT", walletId, amount, reference);
        

        return true;
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getHistory(Long walletId) {

        if (walletId == null) {
            throw new IllegalArgumentException("Invalid wallet ID");
        }

        return ledgerRepository.findByWalletId(walletId);
    }

    @Transactional
    public boolean topUp(
            Long walletId,
            BigDecimal amount,
            String requestId
    ) {

        if (amount == null
                || requestId == null
                || requestId.isBlank()
                || requestId.length() > 100) {
            return false;
        }

        amount = amount.setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(new BigDecimal("5.00")) < 0
                || amount.compareTo(new BigDecimal("10000.00")) > 0) {
            return false;
        }

        return creditWallet(
                walletId,
                amount,
                "TOPUP:" + requestId
        );
    }

    private void auditMovement(
            String action,
            Long walletId,
            BigDecimal amount,
            String reference
    ) {
        if (auditService != null) {
            auditService.recordMoneyMovement(
                    action,
                    "WALLET_SYSTEM",
                    walletId,
                    reference,
                    amount,
                    "Wallet ledger " + action
            );
        }
    }
}