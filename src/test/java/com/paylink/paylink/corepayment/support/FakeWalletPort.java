package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.shared.contracts.WalletPort;

import java.math.BigDecimal;

public class FakeWalletPort implements WalletPort {

    public boolean holdResult = true;
    public boolean captureResult = true;
    public boolean releaseResult = true;

    public int holdCalls = 0;
    public Long heldWalletId;
    public BigDecimal heldAmount;
    public String heldReference;

    public int captureCalls = 0;
    public String capturedReference;

    public int releaseCalls = 0;
    public String releasedReference;

    @Override
    public WalletBalance getBalance(Long walletId) {
        return null;
    }

    @Override
    public boolean holdFunds(Long walletId, BigDecimal amount, String paymentReference) {
        holdCalls++;
        heldWalletId = walletId;
        heldAmount = amount;
        heldReference = paymentReference;
        return holdResult;
    }

    @Override
    public boolean captureHeldFunds(String paymentReference) {
        captureCalls++;
        capturedReference = paymentReference;
        return captureResult;
    }

    @Override
    public boolean releaseHeldFunds(String paymentReference) {
        releaseCalls++;
        releasedReference = paymentReference;
        return releaseResult;
    }

    @Override
    public boolean creditWallet(Long walletId, BigDecimal amount, String reference) {
        return true;
    }
}