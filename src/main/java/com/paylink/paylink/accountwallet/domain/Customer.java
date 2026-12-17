package com.paylink.paylink.accountwallet.domain;

import com.paylink.paylink.shared.contracts.VerificationLevel;

public record Customer(
        Long id,
        String fullName,
        String email,
        VerificationLevel verificationLevel,
        Long walletId
) {}