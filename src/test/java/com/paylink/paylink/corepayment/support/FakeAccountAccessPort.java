package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

public class FakeAccountAccessPort implements AccountAccessPort {

    public VerificationLevel level = VerificationLevel.BASIC;
    public boolean restricted = false;

    @Override
    public VerificationLevel getVerificationLevel(Long customerId) {
        return level;
    }

    @Override
    public boolean getAccountRestrictionStatus(Long customerId) {
        return restricted;
    }
}