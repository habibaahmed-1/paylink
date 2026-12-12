package com.paylink.paylink.shared.contracts;

public interface AccountAccessPort {

    VerificationLevel getVerificationLevel(
            Long customerId
    );

    boolean getAccountRestrictionStatus(
            Long customerId
    );
}